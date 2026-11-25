package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.EndedForegroundRun;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.execution.AgendaOccurrenceProgress;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.time.ClockTicks;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Random;

/**
 * Tracks execution progress and simulation-time pauses for one activated agenda block. Gap filling begins when the
 * action finishes, or at activation if the block has no action.
 */
final class BlockProgress {

    private static final long NO_SELECTION_PAUSE = Long.MIN_VALUE;

    @Getter
    private final long activationGameTime;
    @Getter
    private final GapFillingProgress gapFilling;
    @Nullable
    private final BehaviorInvocation action;
    private final ClockTicks minimumBreak;

    private AgendaOccurrenceProgress actionProgress;
    private long selectionPauseStartGameTime = NO_SELECTION_PAUSE;
    @Nullable
    private ForegroundActionProposal.Planned actionProposal;

    BlockProgress(@Nullable BehaviorInvocation action,
                  long activationGameTime,
                  @Nonnull GapFillingPlan gapFillingPlan,
                  long blockEndDayTime,
                  @Nonnull ClockTicks minimumBreak,
                  @Nonnull Random random) {
        this.action = action;
        this.minimumBreak = minimumBreak;
        this.actionProgress = action == null ? AgendaOccurrenceProgress.FINISHED : AgendaOccurrenceProgress.PENDING;
        this.activationGameTime = activationGameTime;
        this.gapFilling = new GapFillingProgress(gapFillingPlan, blockEndDayTime, minimumBreak, random);
    }

    /**
     * Returns whether the action has finished, so the block is in its gap filling. True from activation for a block
     * without an action.
     */
    boolean isActionFinished() {
        return this.actionProgress == AgendaOccurrenceProgress.FINISHED;
    }

    /**
     * Returns whether the block has an action that has neither started nor finished.
     */
    boolean isActionPending() {
        return this.actionProgress == AgendaOccurrenceProgress.PENDING;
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
                    ExecutionOrigin.PLANNED_BLOCK_ACTION, new AgendaOccurrence(this));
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
     * Marks the action running. An action that already finished stays finished.
     */
    void markActionStarted() {
        if (this.actionProgress == AgendaOccurrenceProgress.PENDING) {
            this.actionProgress = AgendaOccurrenceProgress.RUNNING;
        }
    }

    /**
     * Finishes the action. A failed start begins a selection pause at gameTime, measured in simulation ticks.
     * Repeated reports have no effect.
     */
    void markActionEnded(boolean failedToStart, long gameTime) {
        if (this.actionProgress == AgendaOccurrenceProgress.FINISHED) {
            return;
        }

        this.actionProgress = AgendaOccurrenceProgress.FINISHED;
        if (failedToStart) {
            this.selectionPauseStartGameTime = gameTime;
        }
    }

    /**
     * Closes the block's start window, finishing a pending action, dropping an unstarted gap-filling pick, and ending
     * any ambient pause. A running action or gap-filling pick stays running.
     *
     * @return the action if it was still pending, otherwise null
     */
    @Nullable
    BehaviorInvocation endBlock() {
        this.gapFilling.endBlock();
        if (this.actionProgress != AgendaOccurrenceProgress.PENDING) {
            return null;
        }

        this.actionProgress = AgendaOccurrenceProgress.FINISHED;
        return this.action;
    }

}
