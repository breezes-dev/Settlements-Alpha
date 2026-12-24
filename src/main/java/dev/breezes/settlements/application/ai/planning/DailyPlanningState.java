package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.domain.ai.planning.DatedSleepSchedule;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningArrival;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.time.TimeOfDay;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.time.Duration;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * One villager's planning lifecycle across the current and next calendar days.
 * <p>
 * An arrival is accepted only when it answers the latest generation requested for its day and no result of that
 * generation by an author of equal or higher rank was accepted before it. A next-day result is staged and becomes the
 * adopted bundle only when its day is promoted to the current day. Every accepted result carries the nominal wake its
 * day was requested with.
 * <p>
 * Not thread-safe, except that {@link #deliver} may be called from any thread; use everything else only on the server
 * thread.
 */
public final class DailyPlanningState {

    /**
     * What {@link #accept} did with an arrival.
     */
    public enum ArrivalDecision {

        /**
         * The arrival's day is past or has no request, or its generation is not the latest requested for its day.
         */
        IGNORED_STALE,

        /**
         * A result of the same generation by an author of equal or higher rank was already accepted.
         */
        IGNORED_OUTRANKED,

        /**
         * A producer reported no result for the wanted generation. No bundle changed.
         */
        FAILURE_ACCEPTED,

        /**
         * The result is now the adopted bundle.
         */
        ADOPTED,

        /**
         * The result waits for its day to become the current day.
         */
        STAGED

    }

    /**
     * What {@link #promoteNextDay} did with the next-day request.
     */
    public enum PromotionOutcome {

        /**
         * The next day became the current day and its staged result is now the adopted bundle.
         */
        PROMOTED_WITH_STAGED_RESULT,

        /**
         * The next day became the current day with no result yet.
         */
        PROMOTED_AWAITING_RESULT,

        /**
         * The next-day request's day had already passed, so the request was discarded.
         */
        EXPIRED,

        /**
         * There is no next-day request, or its day has not arrived.
         */
        NO_CHANGE

    }

    /**
     * How long after a {@link #reset} the villager makes no SIS request, so a burst of resets sends one request rather
     * than one per reset.
     */
    static final Duration SIS_REQUEST_SETTLE_DELAY = Duration.ofSeconds(10);

    private final Queue<PlanningArrival> mailbox = new ConcurrentLinkedQueue<>();

    @Nullable
    private DayRequest currentDayRequest;
    @Nullable
    private DayRequest nextDayRequest;
    /**
     * The bundle the villager is living by, or null when none has been adopted.
     */
    @Getter
    @Nullable
    private PlanningBundle adoptedBundle;
    /**
     * The sleep schedule the villager was saved with, or null when none was restored or a bundle was adopted since.
     */
    @Nullable
    private DatedSleepSchedule restoredSleepSchedule;

    private boolean sisSettleHeld;
    private long sisSettleNotBeforeNanos;

    private boolean hasObservedClock;
    private long lastObservedDayTime;
    private float lastObservedDayTimePerTick;

    /**
     * Queues the arrival for the server thread. Safe from any thread.
     */
    public void deliver(@Nonnull PlanningArrival arrival) {
        this.mailbox.add(arrival);
    }

    /**
     * Removes and returns the oldest queued arrival, or null when none is queued.
     */
    @Nullable
    public PlanningArrival pollArrival() {
        return this.mailbox.poll();
    }

    /**
     * Makes the day the current day, requested as the generation planned against the nominal wake, and discards any
     * next-day request that is not for the day after it. The adopted bundle stays adopted until a result of this
     * generation is accepted.
     */
    public void requestCurrentDay(long calendarDay, @Nonnull PlanningGeneration generation, @Nonnull TimeOfDay nominalWake) {
        this.currentDayRequest = new DayRequest(calendarDay, generation, nominalWake);
        if (this.nextDayRequest != null && this.nextDayRequest.calendarDay != calendarDay + 1) {
            this.nextDayRequest = null;
        }
    }

    /**
     * Requests the generation planned against the nominal wake for the day after the current day, replacing any earlier
     * next-day request and its staged result.
     *
     * @throws IllegalStateException    if there is no current day
     * @throws IllegalArgumentException if the day is not exactly one day after the current day
     */
    public void requestNextDay(long calendarDay, @Nonnull PlanningGeneration generation, @Nonnull TimeOfDay nominalWake) {
        Validate.validState(this.currentDayRequest != null, "Next day %d cannot be requested without a current day", calendarDay);
        Validate.isTrue(calendarDay == this.currentDayRequest.calendarDay + 1,
                "Next day %d must be one day after the current day %d", calendarDay, this.currentDayRequest.calendarDay);
        this.nextDayRequest = new DayRequest(calendarDay, generation, nominalWake);
    }

    /**
     * Decides what an arrival changes, and applies it. A delivered bundle for the current or next day must carry the
     * nominal wake its day was requested with.
     *
     * @param currentCalendarDay the calendar day the clock is on now
     * @throws IllegalArgumentException if a delivered bundle that would be accepted has a different nominal wake than
     *                                  its day was requested with
     */
    public ArrivalDecision accept(@Nonnull PlanningArrival arrival, long currentCalendarDay) {
        DayRequest request = this.requestFor(arrival.calendarDay());
        if (arrival.calendarDay() < currentCalendarDay || request == null
                || !request.generation.equals(arrival.generation())) {
            return ArrivalDecision.IGNORED_STALE;
        }

        // Any non-stale answer from SIS ends the request, whether it changes the plan
        if (arrival.author() == PlanAuthor.SIS) {
            request.sisRequestInFlight = false;
        }

        if (request.acceptedAuthor != null && request.acceptedAuthor.getRank() >= arrival.author().getRank()) {
            return ArrivalDecision.IGNORED_OUTRANKED;
        }

        if (!(arrival instanceof PlanningArrival.Delivered(PlanningBundle bundle))) {
            return ArrivalDecision.FAILURE_ACCEPTED;
        }

        Validate.isTrue(bundle.sleepSchedule().nominalWake() == request.nominalWake,
                "Bundle for day %d has nominal wake %s but was requested with %s",
                bundle.calendarDay(), bundle.sleepSchedule().nominalWake(), request.nominalWake);
        request.acceptedAuthor = bundle.author();
        request.acceptedBundle = bundle;
        if (request != this.currentDayRequest) {
            return ArrivalDecision.STAGED;
        }

        this.adopt(bundle);
        // The next day was requested against the old commitment; the lifecycle requests it again against the new one
        if (this.nextDayRequest != null && this.nextDayRequest.nominalWake != bundle.sleepSchedule().nominalNextWake()) {
            this.nextDayRequest = null;
        }

        return ArrivalDecision.ADOPTED;
    }

    /**
     * Makes the next-day request the current day when the clock has reached its day, discards it when its day has
     * passed, and otherwise changes nothing.
     *
     * @param currentCalendarDay the calendar day the clock is on now
     */
    public PromotionOutcome promoteNextDay(long currentCalendarDay) {
        DayRequest next = this.nextDayRequest;
        if (next == null || next.calendarDay > currentCalendarDay) {
            return PromotionOutcome.NO_CHANGE;
        }

        this.nextDayRequest = null;
        if (next.calendarDay < currentCalendarDay) {
            return PromotionOutcome.EXPIRED;
        }

        this.currentDayRequest = next;
        if (next.acceptedBundle == null) {
            return PromotionOutcome.PROMOTED_AWAITING_RESULT;
        }

        this.adopt(next.acceptedBundle);
        return PromotionOutcome.PROMOTED_WITH_STAGED_RESULT;
    }

    /**
     * Restores the sleep schedule the villager was saved with. It stands in for the adopted bundle's schedule until a
     * bundle is adopted, and a {@link #reset} discards it.
     */
    public void restoreSleepSchedule(@Nonnull DatedSleepSchedule savedSchedule) {
        this.restoredSleepSchedule = savedSchedule;
    }

    /**
     * Returns the restored sleep schedule when it plans the day and no bundle was adopted since it was restored.
     */
    public Optional<DaySleepSchedule> restoredSleepScheduleFor(long calendarDay) {
        if (this.restoredSleepSchedule == null || this.restoredSleepSchedule.calendarDay() != calendarDay) {
            return Optional.empty();
        }
        return Optional.of(this.restoredSleepSchedule.sleepSchedule());
    }

    /**
     * Returns the nominal wake the day before commits the day to, present exactly when the adopted bundle, or the
     * restored sleep schedule while no bundle is adopted, plans that day before.
     */
    public Optional<TimeOfDay> committedNominalWakeFor(long calendarDay) {
        if (this.adoptedBundle == null) {
            return this.restoredSleepScheduleFor(calendarDay - 1).map(DaySleepSchedule::nominalNextWake);
        }
        if (this.adoptedBundle.calendarDay() != calendarDay - 1) {
            return Optional.empty();
        }
        return Optional.of(this.adoptedBundle.sleepSchedule().nominalNextWake());
    }

    /**
     * Returns whether the current day may be requested from SIS now.
     *
     * @param wallClockNanos a monotonic wall-clock reading, in nanoseconds
     */
    public boolean canRequestCurrentDayFromSis(long wallClockNanos) {
        DayRequest request = this.currentDayRequest;
        return request != null
                && request.acceptedAuthor != PlanAuthor.SIS
                && !request.sisRequestInFlight
                && (!request.sisRetryHeld || wallClockNanos - request.sisRetryNotBeforeNanos >= 0)
                && this.hasSettled(wallClockNanos);
    }

    /**
     * Returns whether the next-day request for the day may be sent to SIS now: it exists, its SIS request was never
     * marked in flight, and the settle delay after the last {@link #reset} has passed.
     *
     * @param wallClockNanos a monotonic wall-clock reading, in nanoseconds
     */
    public boolean canRequestNextDayFromSis(long calendarDay, long wallClockNanos) {
        return this.hasNextDayRequest(calendarDay)
                && !this.nextDayRequest.sisRequestAsked
                && this.hasSettled(wallClockNanos);
    }

    /**
     * Marks the SIS request for the day as in flight. It stays in flight until an arrival authored by SIS answers that
     * request's generation.
     *
     * @throws IllegalStateException if the day has no request
     */
    public void markSisRequestInFlight(long calendarDay) {
        DayRequest request = this.requestFor(calendarDay);
        Validate.validState(request != null, "Day %d has no request to mark in flight", calendarDay);
        request.sisRequestInFlight = true;
        request.sisRequestAsked = true;
    }

    /**
     * Returns whether the day's generation still awaits SIS and remains relevant at the observed calendar day.
     * A next-day generation may answer on its own day before promotion.
     */
    boolean hasPendingSisRequest(long calendarDay, @Nonnull PlanningGeneration generation, long observedCalendarDay) {
        DayRequest request = this.pendingSisRequest(calendarDay, generation);
        return request != null
                && (calendarDay == observedCalendarDay
                || (request == this.nextDayRequest && calendarDay == observedCalendarDay + 1));
    }

    /**
     * Queues a failure for a still-pending generation, so it can leave the in-flight state even if the clock moves back.
     */
    void failPendingSisRequest(long calendarDay, @Nonnull PlanningGeneration generation) {
        if (this.pendingSisRequest(calendarDay, generation) != null) {
            this.deliver(new PlanningArrival.Failed(generation, calendarDay, PlanAuthor.SIS));
        }
    }

    /**
     * Holds back further SIS requests for the day until the wall-clock reading.
     * Does nothing when the day has no request.
     *
     * @param notBeforeNanos the earliest monotonic wall-clock at which the day may be requested again
     */
    public void holdSisRequestsUntil(long calendarDay, long notBeforeNanos) {
        DayRequest request = this.requestFor(calendarDay);
        if (request != null) {
            request.sisRetryHeld = true;
            request.sisRetryNotBeforeNanos = notBeforeNanos;
        }
    }

    /**
     * Returns the generation wanted for the current day, or null when no current day is requested.
     */
    @Nullable
    public PlanningGeneration currentDayGeneration() {
        return this.currentDayRequest == null ? null : this.currentDayRequest.generation;
    }

    /**
     * Returns the nominal wake the current day was requested with, or null when no current day is requested.
     */
    @Nullable
    public TimeOfDay currentDayNominalWake() {
        return this.currentDayRequest == null ? null : this.currentDayRequest.nominalWake;
    }

    /**
     * Returns the generation wanted for the next day, or null when no next day is requested.
     */
    @Nullable
    public PlanningGeneration nextDayGeneration() {
        if (this.nextDayRequest == null) {
            return null;
        }
        return this.nextDayRequest.generation;
    }

    /**
     * Returns the nominal wake the next day was requested with, or null when no next day is requested.
     */
    @Nullable
    public TimeOfDay nextDayNominalWake() {
        if (this.nextDayRequest == null) {
            return null;
        }
        return this.nextDayRequest.nominalWake;
    }

    /**
     * The accepted bundle for the next-day request, awaiting promotion. Null when the request is absent or has no
     * accepted result.
     */
    @Nullable
    public PlanningBundle stagedNextDayBundle() {
        if (this.nextDayRequest == null) {
            return null;
        }
        return this.nextDayRequest.acceptedBundle;
    }

    /**
     * Returns whether a next-day request exists for the day.
     */
    public boolean hasNextDayRequest(long calendarDay) {
        return this.nextDayRequest != null && this.nextDayRequest.calendarDay == calendarDay;
    }

    /**
     * Records the clock reading and returns whether the clock jumped since the previous reading.
     * <p>
     * The first reading after creation or {@link #reset} is a baseline and never a jump. A reading earlier than the
     * previous one is a backward jump. A reading ahead of the previous one by more than the rate rounded up, plus one
     * tick, is a forward jump, where the rate is the larger of the previous and current rates. A negative rate counts
     * as one day-time tick per tick, and a zero or NaN rate as none. Frozen daylight is ordinary. Allocates nothing.
     *
     * @param dayTime        current absolute world day time, in ticks
     * @param dayTimePerTick day-time ticks the world advances per game tick
     */
    public boolean recordClockAndDetectJump(long dayTime, float dayTimePerTick) {
        float rate = normalizedDayTimeRate(dayTimePerTick);
        boolean isJump = false;
        if (this.hasObservedClock) {
            // Both rates are normalized, because Math.max with a NaN is NaN and would hide every forward jump
            double largestRate = Math.max(this.lastObservedDayTimePerTick, rate);
            isJump = dayTime < this.lastObservedDayTime
                    || dayTime - this.lastObservedDayTime > Math.ceil(largestRate) + 1;
        }

        this.hasObservedClock = true;
        this.lastObservedDayTime = dayTime;
        this.lastObservedDayTimePerTick = rate;
        return isJump;
    }

    /**
     * Forgets both days, the adopted bundle, the restored sleep schedule, every queued arrival, and the observed clock,
     * and holds every SIS request of this villager until the settle delay has passed. The hold defers a request rather
     * than cancelling it. A later reset replaces the hold.
     *
     * @param wallClockNanos a monotonic wall-clock reading, in nanoseconds, taken when the reset happens
     */
    public void reset(long wallClockNanos) {
        // TODO: when a reset abandons a request already sent, SIS keeps working on it. One HTTP stream carries a whole
        //  batch, so stopping one villager's work needs a SIS cancel addressed by request id plus villager id, which
        //  locates it uniquely.
        this.sisSettleHeld = true;
        this.sisSettleNotBeforeNanos = wallClockNanos + SIS_REQUEST_SETTLE_DELAY.toNanos();
        this.currentDayRequest = null;
        this.nextDayRequest = null;
        this.adoptedBundle = null;
        this.restoredSleepSchedule = null;
        this.mailbox.clear();
        this.hasObservedClock = false;
    }

    private void adopt(PlanningBundle bundle) {
        this.adoptedBundle = bundle;
        this.restoredSleepSchedule = null;
    }

    private boolean hasSettled(long wallClockNanos) {
        return !this.sisSettleHeld || wallClockNanos - this.sisSettleNotBeforeNanos >= 0;
    }

    private static float normalizedDayTimeRate(float dayTimePerTick) {
        if (dayTimePerTick < 0) {
            return 1;
        }
        // A NaN fails both comparisons and so becomes zero
        return dayTimePerTick > 0 ? dayTimePerTick : 0;
    }

    @Nullable
    private DayRequest requestFor(long calendarDay) {
        if (this.currentDayRequest != null && this.currentDayRequest.calendarDay == calendarDay) {
            return this.currentDayRequest;
        }
        if (this.nextDayRequest != null && this.nextDayRequest.calendarDay == calendarDay) {
            return this.nextDayRequest;
        }
        return null;
    }

    @Nullable
    private DayRequest pendingSisRequest(long calendarDay, PlanningGeneration generation) {
        DayRequest request = this.requestFor(calendarDay);
        return request != null && request.sisRequestInFlight && request.generation.equals(generation) ? request : null;
    }

    private static final class DayRequest {

        private final long calendarDay;
        private final PlanningGeneration generation;
        private final TimeOfDay nominalWake;
        @Nullable
        private PlanAuthor acceptedAuthor;
        @Nullable
        private PlanningBundle acceptedBundle;
        private boolean sisRequestInFlight;
        private boolean sisRequestAsked;
        private boolean sisRetryHeld;
        private long sisRetryNotBeforeNanos;

        private DayRequest(long calendarDay, PlanningGeneration generation, TimeOfDay nominalWake) {
            this.calendarDay = calendarDay;
            this.generation = generation;
            this.nominalWake = nominalWake;
        }

    }

}
