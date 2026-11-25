package dev.breezes.settlements.domain.ai.planning.invocation;

/**
 * Where a plan may use a behavior.
 */
public enum InvocationUse {

    /**
     * An agenda block's action, or a choice in a block's gap filling.
     */
    AGENDA,

    /**
     * An entry in the day's ranked situational list.
     */
    SITUATIONAL

}
