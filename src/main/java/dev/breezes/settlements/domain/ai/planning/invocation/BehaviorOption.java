package dev.breezes.settlements.domain.ai.planning.invocation;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.Optional;
import java.util.Set;

/**
 * A catalog behavior offered in a villager's planning request.
 *
 * @param behaviorKey     the offered catalog behavior
 * @param supportedInvocationMethods   permitted invocation contexts; nonempty and immutable
 * @param parameterSchema accepted parameters and their argument domains
 */
public record BehaviorOption(
        BehaviorKey behaviorKey,
        Set<InvocationUse> supportedInvocationMethods,
        InvocationParameterSchema parameterSchema
) {

    public BehaviorOption {
        Validate.notNull(behaviorKey, "Behavior option key must not be null");
        Validate.notEmpty(supportedInvocationMethods, "Behavior option %s must support at least one use", behaviorKey);
        Validate.noNullElements(supportedInvocationMethods, "Behavior option %s supported uses must not contain null", behaviorKey);
        supportedInvocationMethods = Set.copyOf(supportedInvocationMethods);
        Validate.notNull(parameterSchema, "Behavior option %s parameter schema must not be null", behaviorKey);
    }

    /**
     * Returns a rejection if the use or supplied arguments are not accepted, or empty if the invocation is valid.
     * Validation applies to the whole invocation without dropping arguments. When several reasons apply, returns one
     * without guaranteeing which.
     *
     * @param invocation an invocation of this option's behavior
     * @param use        where the invocation appears
     * @throws IllegalArgumentException if the invocation names a different behavior
     */
    public Optional<InvocationRejection> findRejection(@Nonnull BehaviorInvocation invocation, @Nonnull InvocationUse use) {
        Validate.isTrue(invocation.behaviorKey().equals(this.behaviorKey),
                "Invocation of %s validated against the behavior option for %s", invocation.behaviorKey(), this.behaviorKey);
        if (!this.supportedInvocationMethods.contains(use)) {
            return Optional.of(InvocationRejection.UNSUPPORTED_USE);
        }

        return this.parameterSchema.findRejection(invocation.arguments());
    }

}
