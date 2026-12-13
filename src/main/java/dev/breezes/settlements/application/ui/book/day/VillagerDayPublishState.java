package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.time.ClockTicks;
import lombok.AccessLevel;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * What the Day publisher has sent one book session, and which Day packets it owes next. Callers fill the observed
 * values, ask which packets are due, and record the ones they sent. Confined to the server thread.
 */
final class VillagerDayPublishState {

    static final int NOTHING = 0;
    static final int TODAY_PLAN = 1;
    static final int TOMORROW_PLAN = 1 << 1;
    static final int PROGRESS = 1 << 2;
    static final int RECORD = 1 << 3;
    static final int EVERYTHING = TODAY_PLAN | TOMORROW_PLAN | PROGRESS | RECORD;

    static final int CHECK_INTERVAL_TICKS = ClockTicks.of(10).getTicksAsInt();

    @Getter(AccessLevel.PACKAGE)
    private final int villagerEntityId;

    /**
     * The progress key of the villager as of the current check, filled by the caller before it asks which packets are
     * due.
     */
    final ProgressKey observedProgressKey = new ProgressKey();
    private final ProgressKey sentProgressKey = new ProgressKey();

    private long observedCalendarDay;
    private int observedTodayPlanSerial;
    @Nullable
    private PlanningBundle observedStagedBundle;
    private int observedRecordVersion;

    private long sentCalendarDay;
    private int sentTodayPlanSerial;
    @Nullable
    private PlanningBundle sentStagedBundle;
    private int sentRecordVersion;

    private long nextCheckGameTime;
    private boolean owesEverything = true;
    private boolean stopped;

    VillagerDayPublishState(int villagerEntityId) {
        this.villagerEntityId = villagerEntityId;
    }

    /**
     * Owes every packet on the next check, which is due at the next game time asked about.
     */
    void markPlanAdopted() {
        this.owesEverything = true;
        this.nextCheckGameTime = Long.MIN_VALUE;
    }

    /**
     * Stops all further sends for the session. A stopped session is never due.
     */
    void stopSending() {
        this.stopped = true;
    }

    /**
     * Whether the check is due at the game time. A new state is due at once.
     */
    boolean isCheckDue(long gameTime) {
        return !this.stopped && gameTime >= this.nextCheckGameTime;
    }

    /**
     * The packets owed now, as a union of the packet constants, and the next check is scheduled from the game time. A
     * baby is owed nothing and the state forgets what it sent, so an adult is owed everything at its next check.
     * The staged bundle is compared by reference. Allocation-free.
     */
    int dueSends(long gameTime,
                 boolean baby,
                 long calendarDay,
                 int todayPlanSerial,
                 @Nullable PlanningBundle observedStagedBundle,
                 int recordVersion) {
        this.nextCheckGameTime = gameTime + CHECK_INTERVAL_TICKS;
        this.observedCalendarDay = calendarDay;
        this.observedTodayPlanSerial = todayPlanSerial;
        this.observedStagedBundle = observedStagedBundle;
        this.observedRecordVersion = recordVersion;

        if (baby) {
            this.owesEverything = true;
            return NOTHING;
        }
        if (this.owesEverything || calendarDay != this.sentCalendarDay || todayPlanSerial != this.sentTodayPlanSerial) {
            return EVERYTHING;
        }

        int due = NOTHING;
        if (observedStagedBundle != this.sentStagedBundle) {
            due |= TOMORROW_PLAN;
        }
        if (!this.observedProgressKey.matches(this.sentProgressKey)) {
            due |= PROGRESS;
        }
        if (recordVersion != this.sentRecordVersion) {
            due |= RECORD;
        }
        return due;
    }

    /**
     * Records that the packets in the union were sent with the values observed at the last check.
     */
    void recordSent(int sentPackets) {
        if ((sentPackets & TODAY_PLAN) != 0) {
            this.sentCalendarDay = this.observedCalendarDay;
            this.sentTodayPlanSerial = this.observedTodayPlanSerial;
        }
        if ((sentPackets & TOMORROW_PLAN) != 0) {
            this.sentStagedBundle = this.observedStagedBundle;
        }
        if ((sentPackets & PROGRESS) != 0) {
            this.sentProgressKey.copyFrom(this.observedProgressKey);
        }
        if ((sentPackets & RECORD) != 0) {
            this.sentRecordVersion = this.observedRecordVersion;
        }
        if (sentPackets == EVERYTHING) {
            this.owesEverything = false;
        }
    }

    /**
     * The scalars whose change makes the progress packet stale. References are compared by identity, so a key's parts
     * must come from values that stay the same object while unchanged.
     */
    static final class ProgressKey {

        int agendaProgressVersion;
        @Nullable
        ForegroundRunId installedRunId;
        @Nullable
        String displayNameKey;
        @Nullable
        ResourceLocation displayIconId;
        // Untyped so these rules load in a unit test, where Minecraft's activities can't
        @Nullable
        Object recordedActivity;
        boolean sleeping;
        int windowBoundariesPassed;

        private boolean matches(ProgressKey other) {
            return this.agendaProgressVersion == other.agendaProgressVersion
                    && Objects.equals(this.installedRunId, other.installedRunId)
                    && this.displayNameKey == other.displayNameKey
                    && this.displayIconId == other.displayIconId
                    && this.recordedActivity == other.recordedActivity
                    && this.sleeping == other.sleeping
                    && this.windowBoundariesPassed == other.windowBoundariesPassed;
        }

        private void copyFrom(ProgressKey other) {
            this.agendaProgressVersion = other.agendaProgressVersion;
            this.installedRunId = other.installedRunId;
            this.displayNameKey = other.displayNameKey;
            this.displayIconId = other.displayIconId;
            this.recordedActivity = other.recordedActivity;
            this.sleeping = other.sleeping;
            this.windowBoundariesPassed = other.windowBoundariesPassed;
        }

    }

}
