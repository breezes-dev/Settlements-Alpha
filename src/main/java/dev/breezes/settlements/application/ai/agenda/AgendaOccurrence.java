package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.PlannedOccurrence;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import javax.annotation.Nonnull;

/**
 * Reports one block-action attempt to its original block progress, even after agenda replacement.
 */
@AllArgsConstructor(access = AccessLevel.PACKAGE)
final class AgendaOccurrence implements PlannedOccurrence {

    private final BlockProgress blockProgress;

    @Override
    public void reportAttemptStarted(long gameTime) {
        this.blockProgress.markActionStarted();
    }

    @Override
    public void reportAttemptEnded(@Nonnull ExecutionOutcome outcome, long gameTime) {
        this.blockProgress.markActionEnded(!outcome.endingReason().impliesActionStarted(), gameTime);
    }

}
