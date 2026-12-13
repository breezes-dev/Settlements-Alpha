package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntFunction;

/**
 * A bounded, transient record of a villager's deeds and replannings for one calendar day.
 * Confined to the server thread.
 */
public final class VillagerDayRecord {

    /**
     * Most entries the record holds.
     */
    public static final int MAX_ENTRIES = 48;

    private static final long NO_DAY = Long.MIN_VALUE;

    private final List<DayRecordEntry> entries = new ArrayList<>(MAX_ENTRIES + 1);
    private final List<DayRecordEntry> entriesView = Collections.unmodifiableList(this.entries);

    /**
     * The held calendar day. Meaningful only after recording begins.
     */
    @Getter
    private long calendarDay = NO_DAY;

    /**
     * When recording began on the held day. Null before a day is held or when coverage is marked as whole.
     */
    @Getter
    @Nullable
    private CivilDateTime coverageStart;

    /**
     * Whether earlier entries were dropped to stay within the entry limit. False before a day is held.
     */
    @Getter
    private boolean droppedEarlierEntries;

    /**
     * The identity of the current recording. Zero before a day is held. Advances on every start, turnover, and
     * restart so a return to a day held before has a new identity.
     */
    @Getter
    private int epoch;

    /**
     * The version of the held record. Zero before a day is held. Advances once for each start, turnover, restart,
     * or append.
     */
    @Getter
    private int version;

    private int nextSequence;

    /**
     * The calendar day of the most recent plan adoption. Unset before the first adoption and retained across
     * turnovers and restarts.
     */
    private long lastAdoptionCalendarDay = NO_DAY;

    /**
     * Starts coverage at the given time on its calendar day and discards any entries already held.
     *
     * @throws NullPointerException if joinedAt is null
     */
    public void startCoverageAt(CivilDateTime joinedAt) {
        Validate.notNull(joinedAt, "Day record join moment must not be null");
        this.resetForCalendarDay(joinedAt.calendarDay(), joinedAt);
    }

    /**
     * Records a deed on the action's end day if it was an agenda block's scheduled action or if it started.
     * A deed changes the held day to its end day if needed. Ignored actions leave the record unchanged.
     *
     * @throws NullPointerException if endedAction is null
     */
    public void recordEndedAction(EndedAction endedAction) {
        Validate.notNull(endedAction, "Day record ended action must not be null");
        ExecutionOutcome outcome = endedAction.outcome();
        if (outcome.origin() != ExecutionOrigin.PLANNED_BLOCK_ACTION && outcome.startedAt() == null) {
            return;
        }
        this.updateHeldDayForEvent(outcome.endedAt());
        this.append(sequence -> new DayRecordDeed(sequence, endedAction));
    }

    /**
     * Records a plan adoption on the calendar day of its time, changing the held day if needed. Appends a
     * replanning entry at that time only when the immediately preceding adoption fell on the same calendar day.
     *
     * @throws NullPointerException if adoptedAt is null
     */
    public void recordPlanAdoption(CivilDateTime adoptedAt) {
        Validate.notNull(adoptedAt, "Day record adoption time must not be null");
        long adoptedCalendarDay = adoptedAt.calendarDay();
        // Change the held day first so its reset cannot discard the replanning entry
        this.updateHeldDayForEvent(adoptedAt);
        // A deed can change the held day before its first plan adoption
        if (this.lastAdoptionCalendarDay == adoptedCalendarDay) {
            this.append(sequence -> new DayRecordReplanning(sequence, adoptedAt));
        }
        this.lastAdoptionCalendarDay = adoptedCalendarDay;
    }

    /**
     * The sequence number of the first retained entry. Zero when the record is empty.
     */
    public int firstSequence() {
        return this.nextSequence - this.entries.size();
    }

    /**
     * The held entries in append order as an unmodifiable view that reflects later changes.
     */
    public List<DayRecordEntry> entries() {
        return this.entriesView;
    }

    /**
     * Returns whether the entries and coverage describe the given calendar day. Returns false before a day is held.
     */
    public boolean isHeldFor(long calendarDay) {
        return this.calendarDay != NO_DAY && this.calendarDay == calendarDay;
    }

    private void updateHeldDayForEvent(CivilDateTime eventAt) {
        long eventCalendarDay = eventAt.calendarDay();
        if (this.calendarDay == NO_DAY || eventCalendarDay < this.calendarDay) {
            // Earlier entries are unavailable when observation starts or returns to a past day
            this.resetForCalendarDay(eventCalendarDay, eventAt);
        } else if (eventCalendarDay > this.calendarDay) {
            this.resetForCalendarDay(eventCalendarDay, null);
        }
    }

    // Whole-day and partial coverage share the reset so old entries cannot carry over into a new epoch
    private void resetForCalendarDay(long newCalendarDay, @Nullable CivilDateTime newCoverageStart) {
        this.calendarDay = newCalendarDay;
        this.coverageStart = newCoverageStart;
        this.droppedEarlierEntries = false;
        this.entries.clear();
        this.nextSequence = 0;
        this.epoch++;
        this.version++;
    }

    private void append(IntFunction<DayRecordEntry> entryForSequence) {
        this.entries.add(entryForSequence.apply(this.nextSequence));
        this.nextSequence++;
        if (this.entries.size() > MAX_ENTRIES) {
            this.entries.removeFirst();
            this.droppedEarlierEntries = true;
        }
        this.version++;
    }

}
