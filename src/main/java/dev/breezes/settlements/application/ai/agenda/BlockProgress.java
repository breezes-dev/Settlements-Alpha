package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.EndedForegroundRun;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.execution.AgendaOccurrenceProgress;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Random;

/**
 * Execution state for one activated agenda block, bound to its original installation.
 * While the block is current, gap filling can begin after its action ends, or at activation for a block with no
 * action.
 */
final class BlockProgress {

    private static final long NO_SELECTION_PAUSE = Long.MIN_VALUE;

    private final InstalledAgenda agenda;
    private final int blockIndex;
    @Getter
    private final long activationGameTime;
    @Nullable
    private final BehaviorInvocation action;
    private final ClockTicks minimumBreak;
    @Getter
    private final GapFillingProgress gapFilling;

    private long selectionPauseStartGameTime = NO_SELECTION_PAUSE;
    @Nullable
    private ForegroundActionProposal.Planned actionProposal;

    BlockProgress(@Nonnull InstalledAgenda agenda,
                  int blockIndex,
                  long activationGameTime,
                  @Nonnull Random random) {
        this.agenda = agenda;
        this.blockIndex = blockIndex;
        this.activationGameTime = activationGameTime;
        this.action = agenda.getBundle().agenda().get(blockIndex).action();
        this.minimumBreak = agenda.getMinimumBreak();
        this.gapFilling = new GapFillingProgress(agenda.gapFillingPlan(blockIndex), agenda.windowEndDayTime(blockIndex),
                this.minimumBreak, random, agenda.getInstallationSerial());
    }

    /**
     * Returns whether the action has finished, so the block is in its gap filling. True from activation for a block
     * without an action.
     */
    boolean isActionFinished() {
        return this.agenda.actionProgressOf(this.blockIndex) == AgendaOccurrenceProgress.FINISHED;
    }

    /**
     * Returns whether the block has an action that has neither started nor finished.
     */
    boolean isActionPending() {
        return this.agenda.actionProgressOf(this.blockIndex) == AgendaOccurrenceProgress.PENDING;
    }

    /**
     * Returns the action's proposal.
     * <p>
     * Repeated calls return the same proposal until the action starts or finishes.
     *
     * @throws IllegalStateException if the action is not pending
     */
    ForegroundActionProposal.Planned proposalForPendingAction() {
        Validate.validState(this.isActionPending(), "The block has no pending action");
        if (this.actionProposal == null) {
            this.actionProposal = new ForegroundActionProposal.Planned(this.action,
                    ExecutionOrigin.PLANNED_BLOCK_ACTION, new AgendaOccurrence(this),
                    this.agenda.getInstallationSerial());
        }

        return this.actionProposal;
    }

    /**
     * Returns whether a run that started at or after this block's activation still imposes its minimum break.
     */
    boolean isMinimumBreakActive(@Nullable EndedForegroundRun lastEndedRun, long gameTime) {
        // Work that began before activation has already delayed the block, so it adds no handover break
        return lastEndedRun != null
                && lastEndedRun.startedAtGameTime() >= this.activationGameTime
                && gameTime < lastEndedRun.endedAtGameTime() + this.minimumBreak.getTicks();
    }

    /**
     * Returns whether selection is paused for the minimum break after a failed start.
     */
    boolean isSelectionPauseActive(long gameTime) {
        return this.selectionPauseStartGameTime != NO_SELECTION_PAUSE
                && gameTime < this.selectionPauseStartGameTime + this.minimumBreak.getTicks();
    }

    /**
     * Marks a pending action as running at the given civil start time. Repeated start reports have no effect.
     */
    void markActionStarted(@Nonnull CivilDateTime startedAt) {
        this.agenda.recordActionStarted(this.blockIndex, startedAt);
    }

    /**
     * Finishes the action with its outcome. A failed start begins a selection pause at gameTime, measured in
     * simulation ticks. Repeated reports have no effect.
     */
    void markActionEnded(@Nonnull ExecutionOutcome outcome, long gameTime) {
        if (this.agenda.recordActionEnded(this.blockIndex, outcome) && !outcome.endingReason().impliesActionStarted()) {
            this.selectionPauseStartGameTime = gameTime;
        }
    }

    /**
     * Drops any unstarted gap-filling pick and ends any ambient pause. Running work continues, and a pending action
     * stays pending so it can be ended with an expiry outcome.
     *
     * @return the block's action if it is still pending, otherwise null
     */
    @Nullable
    BehaviorInvocation closeStartWindow() {
        this.gapFilling.endBlock();
        return this.isActionPending() ? this.action : null;
    }

}
