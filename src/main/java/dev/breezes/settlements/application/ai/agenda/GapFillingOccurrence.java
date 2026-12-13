package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.PlannedOccurrence;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import javax.annotation.Nonnull;

/**
 * A gap-filling attempt whose reports remain bound to its block activation after agenda replacement.
 * A report has no effect once the pick it belongs to is no longer the block's held pick.
 */
@AllArgsConstructor(access = AccessLevel.PACKAGE)
final class GapFillingOccurrence implements PlannedOccurrence {

    private final GapFillingProgress gapFilling;
    private final long pickId;

    @Override
    public void reportAttemptStarted(long gameTime, @Nonnull CivilDateTime startedAt) {
        this.gapFilling.markPickStarted(this.pickId);
    }

    @Override
    public void reportAttemptEnded(@Nonnull ExecutionOutcome outcome, long gameTime) {
        this.gapFilling.markPickEnded(this.pickId, !outcome.endingReason().impliesActionStarted(), gameTime);
    }

}
