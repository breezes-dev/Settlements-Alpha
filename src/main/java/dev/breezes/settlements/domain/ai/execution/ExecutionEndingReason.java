package dev.breezes.settlements.domain.ai.execution;

/**
 * Why an agenda occurrence or a situational attempt ended, whether it started.
 */
public enum ExecutionEndingReason {

    /**
     * The behavior ran until it finished on its own. Completion does not imply that a material effect occurred.
     */
    COMPLETED,

    /**
     * The action never started because the catalog has no behavior for its key.
     */
    MISSING_FROM_CATALOG,

    /**
     * The action never started because the behavior's preconditions failed when it was due to start.
     */
    PRECONDITIONS_FAILED,

    /**
     * The agenda occurrence never started because the time allowed for starting it ran out while it waited, such as
     * its agenda block ending first.
     */
    START_WINDOW_EXPIRED,

    /**
     * The action never started because the behavior threw an exception while its preconditions were checked or while
     * it was starting.
     */
    EXCEPTION_BEFORE_START,

    /**
     * The run was stopped because the behavior threw an exception after it started.
     */
    EXCEPTION_WHILE_RUNNING,

    /**
     * The run was stopped because it reached its simulation-time ceiling.
     */
    RUN_CEILING_REACHED,

    /**
     * The run was stopped because it reached the civil cap imposed at an agenda block boundary or bedtime.
     */
    BLOCK_BOUNDARY_CAP_REACHED,

    /**
     * The run was stopped so that another action could take place while the current activity still admitted this one:
     * a situational rule in a strictly higher tier, or a MAY_INTERRUPT rule stopping interruptible planned work.
     */
    DISPLACED_BY_ANOTHER_ACTION,

    /**
     * The run was stopped because the villager's current activity no longer admits it, such as on danger or a raid
     * phase. Applies even when another action starts afterward.
     */
    ACTIVITY_NO_LONGER_ADMITS,

    /**
     * The run was stopped because a jump in the world clock was detected.
     */
    CLOCK_JUMP_DETECTED,

    /**
     * The run was stopped because the villager's runtime retired, such as on removal, chunk unload, or a brain
     * refresh.
     */
    RUNTIME_RETIRED;

    /**
     * Returns whether an action that ended for this reason had started running.
     */
    public boolean impliesActionStarted() {
        return switch (this) {
            case MISSING_FROM_CATALOG, PRECONDITIONS_FAILED, START_WINDOW_EXPIRED, EXCEPTION_BEFORE_START -> false;
            case COMPLETED, EXCEPTION_WHILE_RUNNING, RUN_CEILING_REACHED, BLOCK_BOUNDARY_CAP_REACHED,
                 DISPLACED_BY_ANOTHER_ACTION, ACTIVITY_NO_LONGER_ADMITS, CLOCK_JUMP_DETECTED, RUNTIME_RETIRED -> true;
        };
    }

}
