package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.EndedForegroundRun;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.DayPlanActivityContext;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Tracks execution progress for one installed agenda.
 * <p>
 * Blocks become current in order, at most once per installation. Moving the civil clock backward preserves progress.
 * Before the current block's window, planned selection is suspended and its action is not due. Selection resumes
 * with the same progress when the clock returns to the window. Simulation-time pauses continue advancing throughout.
 * <p>
 * Not thread-safe; use only on the server thread.
 */
public final class AgendaExecutionState {

    private final List<ExecutionOutcome> expiredOutcomes = new ArrayList<>();
    private final Random random;

    @Nullable
    private InstalledAgenda agenda;

    /**
     * Creates execution state with no installed agenda.
     *
     * @param random random source for gap-filling choices and skip-pause durations
     */
    public AgendaExecutionState(@Nonnull Random random) {
        Validate.notNull(random, "Agenda execution random must not be null");
        this.random = random;
    }

    /**
     * Installs the bundle's agenda with fresh progress, replacing any installed agenda. Blocks whose end is at or
     * before dayTime are skipped without expiry outcomes. A block whose start window contains dayTime becomes
     * current immediately. Previously accumulated expiry outcomes are retained.
     * <p>
     * Gap-filling fit checks use duration estimates captured from the catalog at installation. Behaviors without a
     * catalog descriptor have no minimum fit requirement.
     *
     * @param catalog      source of estimated behavior durations
     * @param rhythm       background rhythm used when no block supplies an intention
     * @param minimumBreak the pause after a run ends or a planned start fails, for as long as this agenda is installed
     * @param gameTime     current simulation time, in ticks
     * @param dayTime      current civil time, in world day-time ticks
     * @throws IllegalArgumentException if the rhythm's wake or bedtime differs from the bundle's exact wake or bedtime
     */
    public void install(@Nonnull PlanningBundle bundle,
                        @Nonnull IBehaviorCatalog catalog,
                        @Nonnull BackgroundActivityRhythm rhythm,
                        @Nonnull ClockTicks minimumBreak,
                        long gameTime,
                        long dayTime) {
        Validate.notNull(bundle, "Agenda bundle must not be null");
        Validate.notNull(catalog, "Behavior catalog must not be null");
        Validate.notNull(rhythm, "Agenda background rhythm must not be null");
        Validate.notNull(minimumBreak, "Agenda minimum break must not be null");
        Validate.isTrue(rhythm.wakeCivil() == bundle.sleepSchedule().wake().civilTick()
                        && rhythm.bedtimeCivil() == bundle.sleepSchedule().bedtime().civilTick(),
                "Background rhythm wake %d and bedtime %d must match the bundle's exact wake and bedtime",
                rhythm.wakeCivil(), rhythm.bedtimeCivil());

        InstalledAgenda installed = new InstalledAgenda(bundle, catalog, rhythm, minimumBreak, dayTime);
        this.agenda = installed;
        this.activateBlockHoldingNow(installed, gameTime, dayTime);
    }

    /**
     * Updates block progress and ambient-pause completion for the supplied simulation and civil times. Records one
     * start-window expiry outcome for each resolved block with an unstarted action. A block resolves at its end even
     * if it never became current; all unresolved blocks end by the exact bedtime. Does not stop foreground behaviors.
     * <p>
     * Does nothing when no agenda is installed. An advance at or past the exact bedtime ends the day for
     * {@link #hasAdvancedToBedtime}.
     *
     * @param gameTime           current simulation time, in ticks
     * @param dayTime            current civil time, in world day-time ticks
     * @param installedRunOrigin the origin of the installed foreground run, or null when none is installed
     * @param lastEndedRun       the villager's most recently ended foreground run, or null when none has ended
     * @param activityReactive   whether the villager's current activity responds to danger, a raid, or a bell
     */
    public void advanceBlocksAndPauses(long gameTime,
                                       long dayTime,
                                       @Nullable ExecutionOrigin installedRunOrigin,
                                       @Nullable EndedForegroundRun lastEndedRun,
                                       boolean activityReactive) {
        InstalledAgenda installed = this.agenda;
        if (installed == null) {
            return;
        }

        BlockProgress currentBlock = installed.currentBlock;
        if (currentBlock != null) {
            currentBlock.getGapFilling().endElapsedAmbientPause(gameTime);
        }

        while (installed.firstUnresolvedBlock < installed.blockCount) {
            int blockIndex = installed.firstUnresolvedBlock;
            BlockProgress activeBlock = installed.currentBlock;
            if (activeBlock != null) {
                if (dayTime < installed.blockEndDayTimes[blockIndex]) {
                    return;
                }

                this.expireCurrentBlock(activeBlock, gameTime, dayTime, installedRunOrigin, lastEndedRun, activityReactive);
                installed.currentBlock = null;
                installed.firstUnresolvedBlock++;
            } else if (dayTime >= installed.blockEndDayTimes[blockIndex]) {
                this.expireBlockThatNeverBecameCurrent(installed, blockIndex, dayTime);
                installed.firstUnresolvedBlock++;
            } else {
                this.activateBlockHoldingNow(installed, gameTime, dayTime);
                return;
            }
        }

        // Every block ends by the bedtime, so no early return above happens at or past it: every block has resolved
        if (dayTime >= installed.bedtimeDayTime) {
            installed.advancedToBedtime = true;
        }
    }

    /**
     * Returns the next eligible planned behavior proposal, or null. Gap filling begins after the block's action
     * finishes, or immediately if it has no action, and may start an ambient pause instead of returning a proposal.
     * <p>
     * Proposal selection requires an unoccupied foreground, an activity that admits planned work, a civil clock that
     * has reached the current block's window, and no active break or selection pause. Selecting a proposal does not
     * start its occurrence.
     * <p>
     * Repeated eligible selections reuse the proposal until an attempt is reported or the block expires. A gap-filling
     * proposal is also discarded if its estimated duration no longer fits before the block ends. The block's action
     * is eligible regardless of its estimated duration.
     * <p>
     * Does not advance block windows or ambient pauses; call advanceBlocksAndPauses with the current times first.
     *
     * @param gameTime              current simulation time, in ticks
     * @param dayTime               current civil time, in world day-time ticks
     * @param installedRunOrigin    the origin of the installed foreground run, or null when none is installed
     * @param lastEndedRun          the villager's most recently ended foreground run, or null when none has ended
     * @param activityAdmitsPlanned whether the villager's current activity admits planned work
     */
    @Nullable
    public ForegroundActionProposal.Planned nextProposal(long gameTime,
                                                         long dayTime,
                                                         @Nullable ExecutionOrigin installedRunOrigin,
                                                         @Nullable EndedForegroundRun lastEndedRun,
                                                         boolean activityAdmitsPlanned) {
        InstalledAgenda installed = this.agenda;
        if (installed == null) {
            return null;
        }

        BlockProgress currentBlock = installed.currentBlock;
        if (currentBlock == null || installedRunOrigin != null || !activityAdmitsPlanned
                || installed.isBeforeCurrentBlockWindow(dayTime)) {
            return null;
        }
        boolean inGapFilling = currentBlock.isActionFinished();
        if (!inGapFilling && !currentBlock.isActionPending()) {
            return null;
        }
        if (currentBlock.isMinimumBreakActive(lastEndedRun, gameTime)
                || currentBlock.isSelectionPauseActive(gameTime)) {
            return null;
        }

        return inGapFilling
                ? currentBlock.getGapFilling().proposalAt(gameTime, dayTime)
                : currentBlock.proposalForPendingAction();
    }

    /**
     * Returns whether the current block's action is due: it is pending, the civil clock has reached the block's
     * window, and the activity admits planned work. The action remains due during a break after another run, even
     * though it cannot start until that break ends.
     * <p>
     * Does not advance block windows or ambient pauses; call advanceBlocksAndPauses with the current times first.
     *
     * @param dayTime               current civil time, in world day-time ticks
     * @param activityAdmitsPlanned whether the villager's current activity admits planned work
     */
    public boolean isBlockActionDue(long dayTime, boolean activityAdmitsPlanned) {
        InstalledAgenda installed = this.agenda;
        if (installed == null || !activityAdmitsPlanned || installed.isBeforeCurrentBlockWindow(dayTime)) {
            return false;
        }

        BlockProgress currentBlock = installed.currentBlock;
        return currentBlock != null && currentBlock.isActionPending();
    }

    /**
     * Removes and returns accumulated start-window expiry outcomes as an immutable list, in expiry order.
     */
    public List<ExecutionOutcome> takeExpiredOutcomes() {
        if (this.expiredOutcomes.isEmpty()) {
            return List.of();
        }

        List<ExecutionOutcome> taken = List.copyOf(this.expiredOutcomes);
        this.expiredOutcomes.clear();
        return taken;
    }

    /**
     * Returns whether an agenda is installed.
     */
    public boolean hasInstalledAgenda() {
        return this.agenda != null;
    }

    /**
     * Returns whether the moment lies within the installed bundle's exact waking window, from the wake up to but not
     * including the bedtime.
     * <p>
     * Always false when no agenda is installed.
     *
     * @param dayTime civil time, in world day-time ticks
     */
    public boolean isWithinWakingWindow(long dayTime) {
        InstalledAgenda installed = this.agenda;
        return installed != null && dayTime >= installed.wakeDayTime && dayTime < installed.bedtimeDayTime;
    }

    /**
     * Returns the background activity at the given civil time: the containing block's intention, or the installed
     * rhythm's activity when that block specifies no intention or no block contains the moment. A block contains
     * moments from its anchor, inclusive, to the next anchor, exclusive, so a block anchored before wake can supply
     * the intention after wake. The final block supplies its intention for all later moments; callers must enforce
     * the waking window.
     * <p>
     * The result is independent of execution progress. Does not check the waking window. Returns null when no agenda
     * is installed. Allocates nothing.
     *
     * @param dayTime civil time within the waking window, in world day-time ticks
     */
    @Nullable
    public DayPlanActivityContext backgroundContextAt(long dayTime) {
        InstalledAgenda installed = this.agenda;
        if (installed == null) {
            return null;
        }

        int nextBlockIndex = installed.firstAnchorAfter(dayTime);
        int containingBlockIndex = (nextBlockIndex < 0 ? installed.blockCount : nextBlockIndex) - 1;
        DayPlanActivityContext intention = containingBlockIndex < 0 ? null : installed.backgroundIntentions[containingBlockIndex];
        return intention != null
                ? intention
                : installed.rhythm.contextAt(WorldCalendar.civilOffsetWithin(installed.calendarDay, dayTime));
    }

    /**
     * Returns whether the advance has reached the exact bedtime, at which every block has resolved. Stays true until
     * the next installation. Allocates nothing.
     */
    public boolean hasAdvancedToBedtime() {
        InstalledAgenda installed = this.agenda;
        return installed != null && installed.advancedToBedtime;
    }

    /**
     * Returns the civil cap for an ordinary run that starts at the given civil moment: the cap of the first unresolved
     * block whose window begins after the start, otherwise the exact bedtime. A block's window begins at its anchor or
     * the exact wake, whichever is later, and the cap never falls before that beginning. Blocks lying wholly outside
     * the waking window do not cap. Returns null for a start at or after the exact bedtime, and when no agenda is
     * installed.
     *
     * @param startDayTime run start in civil time, in world day-time ticks
     */
    @Nullable
    public CivilDateTime ordinaryRunCapStartingAt(long startDayTime) {
        InstalledAgenda installed = this.agenda;
        if (installed == null) {
            return null;
        }
        // Anchors after bedtime must not impose an already-expired cap on work started at night
        if (startDayTime >= installed.bedtimeDayTime) {
            return null;
        }

        int blockIndex = installed.firstLimitingBlockAfter(startDayTime);
        if (blockIndex < 0) {
            return new CivilDateTime(installed.bedtimeDayTime);
        }

        long anchorCap = installed.bundle.ordinaryRunCapAtAnchor(blockIndex).dayTime();
        return new CivilDateTime(Math.max(anchorCap, installed.windowStartDayTimes[blockIndex]));
    }

    /**
     * Returns whether free-time work lasting estimatedTicks, starting at the given civil moment, ends at or
     * before the window start of the first unresolved block whose window begins after the moment, or the exact bedtime
     * when there is none. Blocks lying wholly outside the waking window impose no limit. Always true when no agenda is
     * installed and for a moment at or after the exact bedtime.
     *
     * @param dayTime        current civil time, in world day-time ticks
     * @param estimatedTicks the work's estimated duration, in ticks
     */
    public boolean fitsBeforeNextLimit(long dayTime, long estimatedTicks) {
        InstalledAgenda installed = this.agenda;
        if (installed == null || dayTime >= installed.bedtimeDayTime) {
            return true;
        }

        int blockIndex = installed.firstLimitingBlockAfter(dayTime);
        long limit = blockIndex >= 0 ? installed.windowStartDayTimes[blockIndex] : installed.bedtimeDayTime;
        return dayTime + estimatedTicks <= limit;
    }

    private void activateBlockHoldingNow(InstalledAgenda installed, long gameTime, long dayTime) {
        int blockIndex = installed.firstUnresolvedBlock;
        if (blockIndex >= installed.blockCount) {
            return;
        }

        boolean windowHoldsNow = installed.windowStartDayTimes[blockIndex] <= dayTime
                && dayTime < installed.blockEndDayTimes[blockIndex];
        if (windowHoldsNow) {
            AgendaBlock block = installed.bundle.agenda().get(blockIndex);
            installed.currentBlock = new BlockProgress(block.action(), gameTime,
                    installed.gapFillingPlans[blockIndex], installed.blockEndDayTimes[blockIndex], installed.minimumBreak, this.random);
        }
    }

    private void expireCurrentBlock(BlockProgress block,
                                    long gameTime,
                                    long dayTime,
                                    @Nullable ExecutionOrigin installedRunOrigin,
                                    @Nullable EndedForegroundRun lastEndedRun,
                                    boolean activityReactive) {
        BehaviorInvocation unstartedAction = block.endBlock();
        if (unstartedAction != null) {
            StartWindowExpiryCause cause = expiryCauseFor(block, gameTime, installedRunOrigin, lastEndedRun, activityReactive);
            this.expiredOutcomes.add(startWindowExpiredOutcome(unstartedAction, new CivilDateTime(dayTime), cause));
        }
    }

    private void expireBlockThatNeverBecameCurrent(InstalledAgenda installed, int blockIndex, long dayTime) {
        StartWindowExpiryCause cause = installed.windowStartDayTimes[blockIndex] < installed.blockEndDayTimes[blockIndex]
                ? StartWindowExpiryCause.CLOCK_ADVANCED_PAST_BLOCK
                : StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW;
        BehaviorInvocation action = installed.bundle.agenda().get(blockIndex).action();
        if (action != null) {
            this.expiredOutcomes.add(startWindowExpiredOutcome(action, new CivilDateTime(dayTime), cause));
        }
    }

    private static ExecutionOutcome startWindowExpiredOutcome(BehaviorInvocation invocation,
                                                              CivilDateTime endedAt,
                                                              StartWindowExpiryCause cause) {
        return ExecutionOutcome.builder()
                .behaviorKey(invocation.behaviorKey())
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .endedAt(endedAt)
                .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                .startWindowExpiryCause(cause)
                .build();
    }

    private static StartWindowExpiryCause expiryCauseFor(BlockProgress block,
                                                         long gameTime,
                                                         @Nullable ExecutionOrigin installedRunOrigin,
                                                         @Nullable EndedForegroundRun lastEndedRun,
                                                         boolean activityReactive) {
        // Night REST at the bedtime is the day ending, not an exclusion, so only a reactive activity counts
        if (activityReactive) {
            return StartWindowExpiryCause.ACTIVITY_EXCLUDED_PLANNED_WORK;
        }
        if (installedRunOrigin != null) {
            return installedRunOrigin == ExecutionOrigin.SITUATIONAL
                    ? StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION
                    : StartWindowExpiryCause.EARLIER_PLANNED_WORK;
        }
        if (block.isMinimumBreakActive(lastEndedRun, gameTime)
                && lastEndedRun.origin() == ExecutionOrigin.SITUATIONAL) {
            return StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION;
        }

        // A blocker may have cleared by observation time, but an expiry still requires a cause
        return StartWindowExpiryCause.EARLIER_PLANNED_WORK;
    }

    /**
     * Installed plan and execution progress. A current block, when present, is the first unresolved block.
     */
    private static final class InstalledAgenda {

        private final PlanningBundle bundle;
        private final BackgroundActivityRhythm rhythm;
        private final long calendarDay;
        private final int blockCount;
        private final long[] anchorDayTimes;
        private final long[] windowStartDayTimes;
        private final long[] blockEndDayTimes;
        private final GapFillingPlan[] gapFillingPlans;
        private final DayPlanActivityContext[] backgroundIntentions;
        private final long wakeDayTime;
        private final long bedtimeDayTime;
        private final ClockTicks minimumBreak;

        /**
         * Index of the first unresolved block, or blockCount when all blocks are resolved.
         */
        private int firstUnresolvedBlock;
        @Nullable
        private BlockProgress currentBlock;
        private boolean advancedToBedtime;

        private InstalledAgenda(PlanningBundle bundle,
                                IBehaviorCatalog catalog,
                                BackgroundActivityRhythm rhythm,
                                ClockTicks minimumBreak,
                                long installDayTime) {
            this.bundle = bundle;
            this.rhythm = rhythm;
            this.minimumBreak = minimumBreak;
            this.calendarDay = bundle.calendarDay();
            this.blockCount = bundle.agenda().size();
            this.anchorDayTimes = new long[this.blockCount];
            this.windowStartDayTimes = new long[this.blockCount];
            this.blockEndDayTimes = new long[this.blockCount];
            this.gapFillingPlans = new GapFillingPlan[this.blockCount];
            this.backgroundIntentions = new DayPlanActivityContext[this.blockCount];
            this.bedtimeDayTime = bundle.datedBedtime().dayTime();
            this.wakeDayTime = bundle.datedWake().dayTime();
            for (int blockIndex = 0; blockIndex < this.blockCount; blockIndex++) {
                long anchor = bundle.datedAnchor(blockIndex).dayTime();
                long blockEnd = bundle.blockEnd(blockIndex).dayTime();
                this.anchorDayTimes[blockIndex] = anchor;
                this.windowStartDayTimes[blockIndex] = Math.max(anchor, this.wakeDayTime);
                this.blockEndDayTimes[blockIndex] = blockEnd;
                this.backgroundIntentions[blockIndex] = bundle.agenda().get(blockIndex).backgroundIntention();
                this.gapFillingPlans[blockIndex] = GapFillingPlan.resolve(bundle.agenda().get(blockIndex).gapFilling(), catalog);
            }
            // Bedtime can end a block before its anchor; those blocks are also past when installing at or after bedtime
            while (this.firstUnresolvedBlock < this.blockCount
                    && this.blockEndDayTimes[this.firstUnresolvedBlock] <= installDayTime) {
                this.firstUnresolvedBlock++;
            }
        }

        /**
         * Returns whether the moment precedes the current block's window. Returns false when no block is current.
         */
        private boolean isBeforeCurrentBlockWindow(long dayTime) {
            return this.currentBlock != null && dayTime < this.windowStartDayTimes[this.firstUnresolvedBlock];
        }

        /**
         * Returns the index of the first unresolved block whose window begins strictly after the moment and that does
         * not lie wholly outside the waking window, or -1 when none does.
         */
        private int firstLimitingBlockAfter(long dayTime) {
            for (int blockIndex = this.firstUnresolvedBlock; blockIndex < this.blockCount; blockIndex++) {
                long windowStart = this.windowStartDayTimes[blockIndex];
                if (windowStart > dayTime && windowStart < this.blockEndDayTimes[blockIndex]) {
                    return blockIndex;
                }
            }

            return -1;
        }

        /**
         * Returns the index of the first block anchored strictly after the moment, over every block, or -1 when none
         * is.
         */
        private int firstAnchorAfter(long dayTime) {
            for (int blockIndex = 0; blockIndex < this.blockCount; blockIndex++) {
                if (this.anchorDayTimes[blockIndex] > dayTime) {
                    return blockIndex;
                }
            }

            return -1;
        }

    }

}
