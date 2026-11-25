package dev.breezes.settlements.domain.ai.planning.invocation;

/**
 * Reason a behavior invocation is invalid for the offered behavior option.
 */
public enum InvocationRejection {

    /**
     * The option does not support the invocation's use.
     */
    UNSUPPORTED_USE,

    /**
     * An argument is supplied for a parameter the option does not accept.
     */
    UNDECLARED_ARGUMENT,

    /**
     * A target type filter names a type id outside the option's allowed vocabulary.
     */
    UNADVERTISED_TARGET_TYPE

}
