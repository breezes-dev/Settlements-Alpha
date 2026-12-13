package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import lombok.Builder;

import javax.annotation.Nullable;

/**
 * The result of ending an installed foreground run, with diagnostic context for the ending.
 *
 * @param runId         the run that ended
 * @param actionId      the diagnostic identifier of the action that ended
 * @param endingReason  why the run ended
 * @param endedAction   the catalog action's ending, or null for a non-catalog action
 * @param actionFailure the exception from the action that made the run end; null for any other ending
 * @param stopFailure   the exception the action's stop threw; null when it stopped cleanly
 */
@Builder
public record ForegroundRunEnding(ForegroundRunId runId,
                                  String actionId,
                                  ExecutionEndingReason endingReason,
                                  @Nullable EndedAction endedAction,
                                  @Nullable RuntimeException actionFailure,
                                  @Nullable RuntimeException stopFailure) {
}
