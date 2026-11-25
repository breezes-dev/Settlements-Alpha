package dev.breezes.settlements.domain.ai.execution;

/**
 * Source of an intended foreground action.
 */
public enum ExecutionOrigin {

    /**
     * An agenda block's authored action, scheduled at its anchor.
     */
    PLANNED_BLOCK_ACTION,

    /**
     * An action chosen by an agenda block's gap filling.
     */
    PLANNED_GAP_FILLING,

    /**
     * An action admitted by a situational rule, including standing rules and required responses.
     */
    SITUATIONAL

}
