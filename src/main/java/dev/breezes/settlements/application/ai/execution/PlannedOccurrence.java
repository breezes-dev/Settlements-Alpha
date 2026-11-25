package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;

/**
 * The planned occurrence that owns how one planned attempt started and ended.
 */
public interface PlannedOccurrence {

    /**
     * Reports that the attempt's run is installed.
     * Report at most once per attempt, and never for an attempt that failed to start.
     *
     * @param gameTime simulation time of the call, in ticks
     */
    void reportAttemptStarted(long gameTime);

    /**
     * Reports the attempt's outcome, including failure to start.
     * Report exactly once per attempt, after any started run has stopped and is no longer installed.
     *
     * @param gameTime simulation time of the call, in ticks
     */
    void reportAttemptEnded(ExecutionOutcome outcome, long gameTime);

}
