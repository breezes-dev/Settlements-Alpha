package dev.breezes.settlements.application.ai.inference;

/**
 * Why SIS has no result for a villager, as a failure line's reasonCode. The mod reacts to every code alike.
 */
public enum InferenceFailureReasonCode {

    DEADLINE_EXCEEDED,

    /**
     * The villager's own request item failed SIS's input checks while the rest of the batch proceeded.
     */
    INPUT_INVALID,

    UPSTREAM_FAILED,

    OUTPUT_INVALID,

    INTERNAL_ERROR

}
