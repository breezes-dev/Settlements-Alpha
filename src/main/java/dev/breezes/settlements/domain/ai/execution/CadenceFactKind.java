package dev.breezes.settlements.domain.ai.execution;

/**
 * What a recorded cadence fact says happened for a behavior. Waits anchor on these kinds.
 */
public enum CadenceFactKind {

    /**
     * The behavior reported that its effect took hold.
     */
    EFFECT_COMMITTED,

    /**
     * A started run of the behavior ended, whatever the reason.
     */
    RUN_ENDED,

    /**
     * An attempt to run the behavior failed: it did not start, or the behavior reported that it could not do its work.
     */
    ATTEMPT_FAILED

}
