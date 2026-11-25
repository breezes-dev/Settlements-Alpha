package dev.breezes.settlements.domain.ai.planning.invocation;

import javax.annotation.Nullable;

/**
 * Typed parameter values for a behavior invocation. A null component means that parameter is omitted.
 *
 * @param targetTypeFilter entity types that restrict target selection
 */
public record InvocationArguments(@Nullable TargetTypeFilter targetTypeFilter) {

    /**
     * Arguments with every parameter omitted.
     */
    public static final InvocationArguments NONE = new InvocationArguments(null);

}
