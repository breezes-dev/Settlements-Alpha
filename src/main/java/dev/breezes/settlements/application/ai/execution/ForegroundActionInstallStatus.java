package dev.breezes.settlements.application.ai.execution;

/**
 * Whether a proposal was installed as the villager's foreground run and, if not, why.
 */
public enum ForegroundActionInstallStatus {

    /**
     * The action started and is now the installed run.
     */
    INSTALLED,

    /**
     * The catalog has no behavior for the proposal's key.
     */
    MISSING_FROM_CATALOG,

    /**
     * The action's preconditions returned false.
     */
    PRECONDITIONS_FAILED,

    /**
     * Checking the action's preconditions threw.
     */
    PRECONDITIONS_THREW,

    /**
     * The action's start threw.
     */
    START_THREW

}
