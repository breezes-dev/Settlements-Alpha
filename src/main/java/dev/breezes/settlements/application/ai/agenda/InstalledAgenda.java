package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.execution.AgendaOccurrenceProgress;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.AccessLevel;
import lombok.Getter;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * An installed plan and the sole record of its block actions' progress. Any current block is the first unresolved
 * block.
 * <p>
 * Only this package may change the agenda's progress. Valid reads allocate nothing.
 * <p>
 * Not thread-safe; use only on the server thread.
 */
public final class InstalledAgenda {

    @Getter
    private final PlanningBundle bundle;

    /**
     * Distinguishes this installation from every other made while the villager stays loaded; a reload starts the count
     * again. Always above zero.
     */
    @Getter
    private final int installationSerial;

    @Getter
    private final CivilDateTime installedAt;

    @Getter
    private final int blockCount;

    @Getter(AccessLevel.PACKAGE)
    private final BackgroundActivityRhythm rhythm;
    @Getter(AccessLevel.PACKAGE)
    private final long calendarDay;
    @Getter(AccessLevel.PACKAGE)
    private final long wakeDayTime;
    @Getter(AccessLevel.PACKAGE)
    private final long bedtimeDayTime;
    @Getter(AccessLevel.PACKAGE)
    private final ClockTicks minimumBreak;

    private final long[] anchorDayTimes;
    private final long[] windowStartDayTimes;
    private final long[] windowEndDayTimes;
    private final GapFillingPlan[] gapFillingPlans;
    private final BackgroundActivity[] backgroundIntentions;
    private final AgendaOccurrenceProgress[] actionProgress;
    private final ExecutionOutcome[] actionOutcomes;

    /**
     * The civil start time of each running block action. Entries for other blocks are null.
     */
    private final CivilDateTime[] runningActionStartTimes;

    /**
     * The number of leading blocks installation skipped because their windows were already over.
     */
    private final int skippedBlockCount;

    /**
     * Index of the first unresolved block, or blockCount when all blocks are resolved.
     */
    @Getter(AccessLevel.PACKAGE)
    private int firstUnresolvedBlockIndex;

    /**
     * The current block's progress, or null when no block is current.
     */
    @Nullable
    @Getter(AccessLevel.PACKAGE)
    private BlockProgress currentBlock;

    @Getter(AccessLevel.PACKAGE)
    private boolean advancedToBedtime;

    /**
     * The version of this installation's progress. Different installation serials can have the same version.
     * Rises whenever a block becomes current, an unresolved block resolves, or an action starts or ends. A change
     * in civil time alone leaves the version unchanged.
     */
    @Getter
    private int progressVersion;

    InstalledAgenda(PlanningBundle bundle,
                    IBehaviorCatalog catalog,
                    BackgroundActivityRhythm rhythm,
                    ClockTicks minimumBreak,
                    long installDayTime,
                    int installationSerial) {
        this.bundle = bundle;
        this.installationSerial = installationSerial;
        this.installedAt = new CivilDateTime(installDayTime);
        this.rhythm = rhythm;
        this.minimumBreak = minimumBreak;
        this.calendarDay = bundle.calendarDay();
        this.blockCount = bundle.agenda().size();
        this.anchorDayTimes = new long[this.blockCount];
        this.windowStartDayTimes = new long[this.blockCount];
        this.windowEndDayTimes = new long[this.blockCount];
        this.gapFillingPlans = new GapFillingPlan[this.blockCount];
        this.backgroundIntentions = new BackgroundActivity[this.blockCount];
        this.actionProgress = new AgendaOccurrenceProgress[this.blockCount];
        this.actionOutcomes = new ExecutionOutcome[this.blockCount];
        this.runningActionStartTimes = new CivilDateTime[this.blockCount];
        this.bedtimeDayTime = bundle.datedBedtime().dayTime();
        this.wakeDayTime = bundle.datedWake().dayTime();
        for (int blockIndex = 0; blockIndex < this.blockCount; blockIndex++) {
            long anchor = bundle.datedAnchor(blockIndex).dayTime();
            this.anchorDayTimes[blockIndex] = anchor;
            this.windowStartDayTimes[blockIndex] = Math.max(anchor, this.wakeDayTime);
            this.windowEndDayTimes[blockIndex] = bundle.blockEnd(blockIndex).dayTime();
            this.backgroundIntentions[blockIndex] = bundle.agenda().get(blockIndex).backgroundIntention();
            this.gapFillingPlans[blockIndex] = GapFillingPlan.resolve(bundle.agenda().get(blockIndex).gapFilling(), catalog);
            this.actionProgress[blockIndex] = bundle.agenda().get(blockIndex).action() == null
                    ? AgendaOccurrenceProgress.FINISHED
                    : AgendaOccurrenceProgress.PENDING;
        }
        // At or after bedtime, even blocks with later anchors are past because bedtime caps their windows
        int skipped = 0;
        while (skipped < this.blockCount && this.windowEndDayTimes[skipped] <= installDayTime) {
            skipped++;
        }
        this.skippedBlockCount = skipped;
        this.firstUnresolvedBlockIndex = skipped;
    }

    /**
     * The block's activation or resolution state.
     *
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    public AgendaBlockPosition positionOf(int blockIndex) {
        Objects.checkIndex(blockIndex, this.blockCount);
        if (blockIndex < this.firstUnresolvedBlockIndex) {
            return AgendaBlockPosition.RESOLVED;
        }

        return blockIndex == this.firstUnresolvedBlockIndex && this.currentBlock != null
                ? AgendaBlockPosition.CURRENT
                : AgendaBlockPosition.AHEAD;
    }

    /**
     * The inclusive start of the block's window in world day-time ticks. The start is the block's anchor, clamped to
     * the exact wake time when the anchor is earlier.
     *
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    public long windowStartDayTime(int blockIndex) {
        Objects.checkIndex(blockIndex, this.blockCount);
        return this.windowStartDayTimes[blockIndex];
    }

    /**
     * The exclusive end of the block's window in world day-time ticks. The end is the next block's anchor capped at
     * the exact bedtime, or the exact bedtime for the final block. A window with no waking time ends at or before its
     * start.
     *
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    public long windowEndDayTime(int blockIndex) {
        Objects.checkIndex(blockIndex, this.blockCount);
        return this.windowEndDayTimes[blockIndex];
    }

    /**
     * How many window starts and window ends, over all blocks, are at or before the given world day-time. It rises as
     * the clock passes a boundary and falls when the clock is set back. Allocation-free.
     */
    public int windowBoundariesPassedAt(long dayTime) {
        int passed = 0;
        for (int blockIndex = 0; blockIndex < this.blockCount; blockIndex++) {
            if (this.windowStartDayTimes[blockIndex] <= dayTime) {
                passed++;
            }
            if (this.windowEndDayTimes[blockIndex] <= dayTime) {
                passed++;
            }
        }
        return passed;
    }

    /**
     * The block action's standing at the given civil time, or null for a block with no action.
     * <p>
     * A window with no waking time is always outside waking hours, including after a skip or an expiry. Otherwise,
     * skipped, running, and ended actions keep their standing when civil time changes.
     *
     * @param dayTime civil time, in world day-time ticks
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    @Nullable
    public AgendaActionStanding actionStandingAt(int blockIndex, long dayTime) {
        Objects.checkIndex(blockIndex, this.blockCount);
        if (this.bundle.agenda().get(blockIndex).action() == null) {
            return null;
        }
        if (this.windowStartDayTimes[blockIndex] >= this.windowEndDayTimes[blockIndex]) {
            return AgendaActionStanding.OUTSIDE_WAKING_HOURS;
        }
        if (blockIndex < this.skippedBlockCount) {
            return AgendaActionStanding.SKIPPED_AT_INSTALLATION;
        }

        AgendaOccurrenceProgress progress = this.actionProgress[blockIndex];
        if (progress == AgendaOccurrenceProgress.RUNNING) {
            return AgendaActionStanding.RUNNING;
        }
        if (progress == AgendaOccurrenceProgress.FINISHED) {
            return AgendaActionStanding.ENDED;
        }
        if (dayTime < this.windowStartDayTimes[blockIndex]) {
            return AgendaActionStanding.UPCOMING;
        }

        return dayTime < this.windowEndDayTimes[blockIndex] && this.positionOf(blockIndex) == AgendaBlockPosition.CURRENT
                ? AgendaActionStanding.WAITING
                : AgendaActionStanding.AGENDA_BEHIND_THE_CLOCK;
    }

    /**
     * The outcome that ended the block's action, or null when the block has no action, installation skipped the block,
     * or the action has yet to end.
     *
     * @throws IndexOutOfBoundsException if the index is outside the agenda
     */
    @Nullable
    public ExecutionOutcome actionOutcomeOf(int blockIndex) {
        Objects.checkIndex(blockIndex, this.blockCount);
        return this.actionOutcomes[blockIndex];
    }

    /**
     * The block action's civil start time, or null when the block has no action or its action has never started.
     *
     * @throws IndexOutOfBoundsException if blockIndex is negative or at least the block count
     */
    @Nullable
    public CivilDateTime actionStartedAtOf(int blockIndex) {
        Objects.checkIndex(blockIndex, this.blockCount);
        ExecutionOutcome outcome = this.actionOutcomes[blockIndex];
        return outcome == null ? this.runningActionStartTimes[blockIndex] : outcome.startedAt();
    }

    GapFillingPlan gapFillingPlan(int blockIndex) {
        return this.gapFillingPlans[blockIndex];
    }

    @Nullable
    BackgroundActivity backgroundIntention(int blockIndex) {
        return this.backgroundIntentions[blockIndex];
    }

    AgendaOccurrenceProgress actionProgressOf(int blockIndex) {
        return this.actionProgress[blockIndex];
    }

    /**
     * Makes the block current.
     *
     * @param block progress for the first unresolved block before it becomes current
     */
    void activateBlock(BlockProgress block) {
        this.currentBlock = block;
        this.progressVersion++;
    }

    /**
     * Resolves the first unresolved block. The block can resolve without becoming current, and its action can keep
     * running after resolution.
     */
    void resolveFirstUnresolvedBlock() {
        this.currentBlock = null;
        this.firstUnresolvedBlockIndex++;
        this.progressVersion++;
    }

    void markAdvancedToBedtime() {
        this.advancedToBedtime = true;
    }

    /**
     * Marks the block's pending action as running and records its civil start time. Repeated reports preserve the
     * first start.
     *
     * @param startedAt the civil time the action began
     */
    void recordActionStarted(int blockIndex, CivilDateTime startedAt) {
        if (this.actionProgress[blockIndex] == AgendaOccurrenceProgress.PENDING) {
            this.actionProgress[blockIndex] = AgendaOccurrenceProgress.RUNNING;
            this.runningActionStartTimes[blockIndex] = startedAt;
            this.progressVersion++;
        }
    }

    /**
     * Ends the block's action with the outcome, even if the action never started. An action that already ended
     * keeps its first outcome.
     *
     * @return whether this call ended the action, false for a block with no action
     */
    boolean recordActionEnded(int blockIndex, ExecutionOutcome outcome) {
        if (this.actionProgress[blockIndex] == AgendaOccurrenceProgress.FINISHED) {
            return false;
        }

        this.actionProgress[blockIndex] = AgendaOccurrenceProgress.FINISHED;
        this.actionOutcomes[blockIndex] = outcome;
        // The outcome is the sole source of the start time after the action ends
        this.runningActionStartTimes[blockIndex] = null;
        this.progressVersion++;
        return true;
    }

    /**
     * Returns whether the moment precedes the current block's window. Returns false when no block is current.
     */
    boolean isBeforeCurrentBlockWindow(long dayTime) {
        return this.currentBlock != null && dayTime < this.windowStartDayTimes[this.firstUnresolvedBlockIndex];
    }

    /**
     * The index of the first unresolved block whose window begins strictly after the given time and contains waking
     * time, or -1 when no such block exists.
     */
    int firstLimitingBlockIndexAfter(long dayTime) {
        for (int blockIndex = this.firstUnresolvedBlockIndex; blockIndex < this.blockCount; blockIndex++) {
            long windowStart = this.windowStartDayTimes[blockIndex];
            if (windowStart > dayTime && windowStart < this.windowEndDayTimes[blockIndex]) {
                return blockIndex;
            }
        }

        return -1;
    }

    /**
     * The index of the first block anchored strictly after the given time, including resolved blocks, or -1 when no
     * such block exists.
     */
    int firstBlockIndexAnchoredAfter(long dayTime) {
        for (int blockIndex = 0; blockIndex < this.blockCount; blockIndex++) {
            if (this.anchorDayTimes[blockIndex] > dayTime) {
                return blockIndex;
            }
        }

        return -1;
    }

}
