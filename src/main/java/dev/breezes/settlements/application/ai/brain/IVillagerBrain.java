package dev.breezes.settlements.application.ai.brain;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.application.ai.planning.DailyPlanningState;
import dev.breezes.settlements.application.ai.situational.SituationalIntentionState;
import dev.breezes.settlements.application.ai.situational.SituationalProbeClocks;
import dev.breezes.settlements.application.ai.threat.IThreatResponse;
import dev.breezes.settlements.domain.ai.brain.IBrain;
import dev.breezes.settlements.domain.ai.execution.ExecutionFeedbackLog;
import dev.breezes.settlements.domain.ai.execution.VillagerDayRecord;

/**
 * A villager's brain: the shared brain contract plus the cognition only villagers have.
 */
public interface IVillagerBrain extends IBrain {

    IThreatResponse threats();

    /**
     * Returns the villager's foreground execution state.
     */
    ForegroundActionExecutionState foregroundExecution();

    /**
     * The villager's activity arbiter. Server thread only.
     */
    ActivityArbiter activity();

    /**
     * Returns the villager's agenda execution state.
     */
    AgendaExecutionState agendaExecution();

    /**
     * Returns the villager's daily planning state.
     */
    DailyPlanningState dailyPlanning();

    /**
     * Returns the villager's adopted situational intentions.
     */
    SituationalIntentionState situationalIntentions();

    /**
     * Returns the villager's record of when each behavior last had an effect, a run ending, and a failed attempt.
     */
    BehaviorCadenceFacts cadenceFacts();

    /**
     * Returns the villager's probe clocks for situational rules.
     */
    SituationalProbeClocks situationalProbeClocks();

    /**
     * Returns the log of the villager's recent execution outcomes.
     */
    ExecutionFeedbackLog executionFeedback();

    /**
     * The day record owned by this brain.
     */
    VillagerDayRecord dayRecord();

}
