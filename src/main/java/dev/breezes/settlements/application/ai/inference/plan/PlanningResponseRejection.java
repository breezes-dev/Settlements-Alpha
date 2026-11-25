package dev.breezes.settlements.application.ai.inference.plan;

/**
 * Why one villager's PLAN response line was rejected.
 *
 * @param reason      the kind of defect
 * @param jsonPointer where in the line, as an RFC 6901 JSON Pointer
 * @param detail      what was wrong, for logs
 */
public record PlanningResponseRejection(Reason reason, String jsonPointer, String detail) {

    /**
     * The kind of defect that rejected a line.
     */
    public enum Reason {

        /**
         * The line holds an unknown key, both or neither of plan and failure, or a malformed failure.
         */
        MALFORMED_LINE,

        /**
         * A member of the plan, its sleep times, or a block is missing, unknown, or of the wrong type.
         */
        MALFORMED_PLAN,

        /**
         * A block's intention is not one of the background activities the contract defines.
         */
        UNSUPPORTED_INTENTION,

        /**
         * A block's anchor is before the nominal wake or not before the nominal bedtime.
         */
        ANCHOR_OUTSIDE_NOMINAL_WINDOW,

        /**
         * The situational list holds more entries than a planning bundle accepts, counted before any is dropped.
         */
        TOO_MANY_SITUATIONAL_INTENTIONS,

        /**
         * The decoded values break an invariant of the sleep schedule, an agenda block, or the planning bundle.
         */
        DOMAIN_INVARIANT_VIOLATED

    }

}
