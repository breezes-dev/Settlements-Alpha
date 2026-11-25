package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import lombok.Builder;

import javax.annotation.Nullable;

/**
 * How one installed run ended, with the failures its ending met so the caller can log them.
 *
 * @param runId            the run that ended
 * @param actionId         the ended action's diagnostic identifier
 * @param endingReason     why the run ended
 * @param outcome          the outcome the run produced; null when its action is not a catalog behavior
 * @param actionFailure    the exception from the action that made the run end; null for any other ending
 * @param stopFailure      the exception the action's stop threw; null when it stopped cleanly
 */
@Builder
public record ForegroundRunEnding(ForegroundRunId runId,
                                  String actionId,
                                  ExecutionEndingReason endingReason,
                                  @Nullable ExecutionOutcome outcome,
                                  @Nullable RuntimeException actionFailure,
                                  @Nullable RuntimeException stopFailure) {
}
