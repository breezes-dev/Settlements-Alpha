package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.EndedForegroundRun;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import lombok.Getter;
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

    private final List<EndedAction> expiredActions = new ArrayList<>();
    private final Random random;

    /**
     * The installed agenda, or null before the first installation.
     */
    @Getter
    @Nullable
    private InstalledAgenda installedAgenda;

    /**
     * Counter used to issue installation serials. Zero before the first serial is issued.
     */
    private int installationSerial;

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
     * Installs the bundle's agenda with fresh progress, replacing any installed agenda. Skips blocks ending at or
     * before dayTime without queuing their actions as expired. A block whose start window contains dayTime becomes
     * current immediately. Retains any actions already queued by start-window expiry.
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

        InstalledAgenda installed = new InstalledAgenda(bundle, catalog, rhythm, minimumBreak, dayTime,
                ++this.installationSerial);
        this.installedAgenda = installed;
        this.activateBlockHoldingNow(installed, gameTime, dayTime);
    }

    /**
     * Updates block progress and ambient-pause completion for the supplied simulation and civil times. Records an
     * expiry outcome and queues an ended action for each resolved block with an unstarted action. A block resolves at
     * its end even if it never became current. All unresolved blocks end by the exact bedtime. Does not stop
     * foreground behaviors.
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
        InstalledAgenda installed = this.installedAgenda;
        if (installed == null) {
            return;
        }

        BlockProgress currentBlock = installed.getCurrentBlock();
        if (currentBlock != null) {
            currentBlock.getGapFilling().endElapsedAmbientPause(gameTime);
        }

        while (installed.getFirstUnresolvedBlockIndex() < installed.getBlockCount()) {
            int blockIndex = installed.getFirstUnresolvedBlockIndex();
            BlockProgress activeBlock = installed.getCurrentBlock();
            if (activeBlock != null) {
                if (dayTime < installed.windowEndDayTime(blockIndex)) {
                    return;
                }

                this.expireCurrentBlock(installed, blockIndex, activeBlock, gameTime, dayTime, installedRunOrigin,
                        lastEndedRun, activityReactive);
                installed.resolveFirstUnresolvedBlock();
            } else if (dayTime >= installed.windowEndDayTime(blockIndex)) {
                this.expireBlockThatNeverBecameCurrent(installed, blockIndex, dayTime);
                installed.resolveFirstUnresolvedBlock();
            } else {
                this.activateBlockHoldingNow(installed, gameTime, dayTime);
                return;
            }
        }

        // Every block ends by the bedtime, so no early return above happens at or past it: every block has resolved
        if (dayTime >= installed.getBedtimeDayTime()) {
            installed.markAdvancedToBedtime();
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
        InstalledAgenda installed = this.installedAgenda;
        if (installed == null) {
            return null;
        }

        BlockProgress currentBlock = installed.getCurrentBlock();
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
        InstalledAgenda installed = this.installedAgenda;
        if (installed == null || !activityAdmitsPlanned || installed.isBeforeCurrentBlockWindow(dayTime)) {
            return false;
        }

        BlockProgress currentBlock = installed.getCurrentBlock();
        return currentBlock != null && currentBlock.isActionPending();
    }

    /**
     * Removes queued actions whose start windows expired. Returns an immutable list in expiry order, empty when
     * nothing was queued.
     */
    public List<EndedAction> takeExpiredActions() {
        if (this.expiredActions.isEmpty()) {
            return List.of();
        }

        List<EndedAction> taken = List.copyOf(this.expiredActions);
        this.expiredActions.clear();
        return taken;
    }

    /**
     * Returns whether an agenda is installed.
     */
    public boolean hasInstalledAgenda() {
        return this.installedAgenda != null;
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
        InstalledAgenda installed = this.installedAgenda;
        return installed != null && dayTime >= installed.getWakeDayTime() && dayTime < installed.getBedtimeDayTime();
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
    public BackgroundActivity backgroundActivityAt(long dayTime) {
        InstalledAgenda installed = this.installedAgenda;
        if (installed == null) {
            return null;
        }

        int nextBlockIndex = installed.firstBlockIndexAnchoredAfter(dayTime);
        int containingBlockIndex = (nextBlockIndex < 0 ? installed.getBlockCount() : nextBlockIndex) - 1;
        BackgroundActivity intention = containingBlockIndex < 0 ? null : installed.backgroundIntention(containingBlockIndex);
        return intention != null
                ? intention
                : installed.getRhythm().activityAt(WorldCalendar.civilOffsetWithin(installed.getCalendarDay(), dayTime));
    }

    /**
     * Returns whether the advance has reached the exact bedtime, at which every block has resolved. Stays true until
     * the next installation. Allocates nothing.
     */
    public boolean hasAdvancedToBedtime() {
        InstalledAgenda installed = this.installedAgenda;
        return installed != null && installed.isAdvancedToBedtime();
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
        InstalledAgenda installed = this.installedAgenda;
        if (installed == null) {
            return null;
        }
        // Anchors after bedtime must not impose an already-expired cap on work started at night
        if (startDayTime >= installed.getBedtimeDayTime()) {
            return null;
        }

        int blockIndex = installed.firstLimitingBlockIndexAfter(startDayTime);
        if (blockIndex < 0) {
            return new CivilDateTime(installed.getBedtimeDayTime());
        }

        long anchorCap = installed.getBundle().ordinaryRunCapAtAnchor(blockIndex).dayTime();
        return new CivilDateTime(Math.max(anchorCap, installed.windowStartDayTime(blockIndex)));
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
        InstalledAgenda installed = this.installedAgenda;
        if (installed == null || dayTime >= installed.getBedtimeDayTime()) {
            return true;
        }

        int blockIndex = installed.firstLimitingBlockIndexAfter(dayTime);
        long limit = blockIndex >= 0 ? installed.windowStartDayTime(blockIndex) : installed.getBedtimeDayTime();
        return dayTime + estimatedTicks <= limit;
    }

    private void activateBlockHoldingNow(InstalledAgenda installed, long gameTime, long dayTime) {
        int blockIndex = installed.getFirstUnresolvedBlockIndex();
        if (blockIndex >= installed.getBlockCount()) {
            return;
        }

        boolean windowHoldsNow = installed.windowStartDayTime(blockIndex) <= dayTime
                && dayTime < installed.windowEndDayTime(blockIndex);
        if (windowHoldsNow) {
            installed.activateBlock(new BlockProgress(installed, blockIndex, gameTime, this.random));
        }
    }

    private void expireCurrentBlock(InstalledAgenda installed,
                                    int blockIndex,
                                    BlockProgress block,
                                    long gameTime,
                                    long dayTime,
                                    @Nullable ExecutionOrigin installedRunOrigin,
                                    @Nullable EndedForegroundRun lastEndedRun,
                                    boolean activityReactive) {
        BehaviorInvocation unstartedAction = block.closeStartWindow();
        if (unstartedAction != null) {
            StartWindowExpiryCause cause = expiryCauseFor(block, gameTime, installedRunOrigin, lastEndedRun, activityReactive);
            this.expireBlockAction(installed, blockIndex, unstartedAction, dayTime, cause);
        }
    }

    private void expireBlockThatNeverBecameCurrent(InstalledAgenda installed, int blockIndex, long dayTime) {
        StartWindowExpiryCause cause = installed.windowStartDayTime(blockIndex) < installed.windowEndDayTime(blockIndex)
                ? StartWindowExpiryCause.CLOCK_ADVANCED_PAST_BLOCK
                : StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW;
        BehaviorInvocation action = installed.getBundle().agenda().get(blockIndex).action();
        if (action != null) {
            this.expireBlockAction(installed, blockIndex, action, dayTime, cause);
        }
    }

    /**
     * Ends the block's unstarted action and queues its ending with the same outcome recorded for the block.
     */
    private void expireBlockAction(InstalledAgenda installed,
                                   int blockIndex,
                                   BehaviorInvocation action,
                                   long dayTime,
                                   StartWindowExpiryCause cause) {
        ExecutionOutcome outcome = ExecutionOutcome.builder()
                .behaviorKey(action.behaviorKey())
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .endedAt(new CivilDateTime(dayTime))
                .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                .startWindowExpiryCause(cause)
                .build();
        installed.recordActionEnded(blockIndex, outcome);
        this.expiredActions.add(EndedAction.builder()
                .outcome(outcome)
                .reason(action.reason())
                .installationSerial(installed.getInstallationSerial())
                .build());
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

}
