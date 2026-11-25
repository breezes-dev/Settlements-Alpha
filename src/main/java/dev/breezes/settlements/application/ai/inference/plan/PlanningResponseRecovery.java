package dev.breezes.settlements.application.ai.inference.plan;

/**
 * A local recovery applied while decoding one villager's PLAN response line.
 */
public record PlanningResponseRecovery(
        /**
         * The recovery applied.
         */
        Kind kind,
        /**
         * The affected location in the response line, as an RFC 6901 JSON Pointer.
         */
        String jsonPointer,
        /**
         * A diagnostic description of the defect.
         */
        String detail
) {

    /**
     * The change made by a local recovery.
     */
    public enum Kind {

        /**
         * Dropped one invocation, or the weighted choice holding it.
         */
        INVOCATION_DROPPED,

        /**
         * Replaced a block's gap filling with ambient filling.
         */
        GAP_FILLING_REPLACED_WITH_AMBIENT,

        /**
         * Removed a block's action and replaced its gap filling with ambient filling, preserving its anchor,
         * lateness, and intention.
         */
        BLOCK_CONTENTS_REPLACED_WITH_AMBIENT

    }

}
