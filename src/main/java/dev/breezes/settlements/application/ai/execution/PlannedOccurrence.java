package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.world.CivilDateTime;

/**
 * The planned occurrence that owns how one planned attempt started and ended.
 */
public interface PlannedOccurrence {

    /**
     * Reports the successful installation of the attempt's run. Report at most once per attempt.
     *
     * @param gameTime  simulation time at installation, in ticks
     * @param startedAt civil time at installation
     */
    void reportAttemptStarted(long gameTime, CivilDateTime startedAt);

    /**
     * Reports the attempt's outcome, including failure to start.
     * Report exactly once per attempt, after any started run has stopped and is no longer installed.
     *
     * @param gameTime simulation time of the call, in ticks
     */
    void reportAttemptEnded(ExecutionOutcome outcome, long gameTime);

}
