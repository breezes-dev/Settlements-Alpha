package dev.breezes.settlements.domain.ai.planning;

/**
 * Execution state of a single {@link PlanSlot}.
 * <p>
 * Normal transition: {@code PENDING → ACTIVE → COMPLETED}. A slot that fails to start moves
 * directly {@code PENDING → SKIPPED}. Every ending finishes a slot; a finished slot is never
 * attempted again.
 */
public enum PlanSlotStatus {

    /**
     * Slot is queued and has not yet started.
     */
    PENDING,

    /**
     * The associated behavior is currently running.
     */
    ACTIVE,

    /**
     * The behavior ran to natural completion.
     */
    COMPLETED,

    /**
     * The slot was bypassed because its behavior could not start, or because its run threw or reached its
     * ceiling.
     */
    SKIPPED,

    /**
     * The behavior was stopped before it finished, such as by another action, a change of activity, or a clock jump.
     */
    INTERRUPTED,
    ;

}
