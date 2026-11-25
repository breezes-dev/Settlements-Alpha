package dev.breezes.settlements.domain.ai.planning.invocation;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import org.apache.commons.lang3.Validate;

/**
 * A request to perform one catalog behavior with typed arguments, in an agenda or as a situational intention.
 *
 * @param behaviorKey behavior to perform; the reserved {@link AmbientInvocation#ID} is rejected
 * @param reason      the villager's explanation, possibly empty; at most MAX_REASON_CODE_POINTS Unicode code points
 * @param arguments   supplied parameter values; use {@link InvocationArguments#NONE} to supply none
 */
public record BehaviorInvocation(BehaviorKey behaviorKey, String reason, InvocationArguments arguments)
        implements AgendaInvocation {

    public BehaviorInvocation {
        Validate.notNull(behaviorKey, "Behavior invocation key must not be null");
        Validate.isTrue(!behaviorKey.id().equals(AmbientInvocation.ID),
                "Behavior invocation key '%s' is reserved for ambient invocations", behaviorKey);
        Validate.notNull(reason, "Behavior invocation reason must not be null for %s", behaviorKey);
        Validate.isTrue(AgendaInvocation.isReasonWithinLimit(reason),
                "Behavior invocation reason for %s must be at most %d code points", behaviorKey, MAX_REASON_CODE_POINTS);
        Validate.notNull(arguments, "Behavior invocation arguments must not be null for %s", behaviorKey);
    }

}
