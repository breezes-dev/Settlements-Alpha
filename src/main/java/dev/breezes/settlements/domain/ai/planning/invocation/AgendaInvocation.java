package dev.breezes.settlements.domain.ai.planning.invocation;

import javax.annotation.Nonnull;

/**
 * An authored agenda invocation. Behaviors can be block actions or gap-filling entries; ambient pauses are filler only.
 * Equal values can represent separate intended occurrences.
 */
public sealed interface AgendaInvocation permits BehaviorInvocation, AmbientInvocation {

    /**
     * Longest accepted reason, in Unicode code points.
     */
    int MAX_REASON_CODE_POINTS = 250;

    /**
     * Returns whether the reason fits within MAX_REASON_CODE_POINTS Unicode code points.
     * Accepts an empty reason.
     */
    static boolean isReasonWithinLimit(@Nonnull String reason) {
        return reason.codePointCount(0, reason.length()) <= MAX_REASON_CODE_POINTS;
    }

    /**
     * Returns why the villager intends this invocation, or an empty string when no reason is supplied.
     * The reason explains the choice without restricting execution.
     */
    String reason();

}
