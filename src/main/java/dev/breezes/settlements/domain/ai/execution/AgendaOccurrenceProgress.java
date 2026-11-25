package dev.breezes.settlements.domain.ai.execution;

/**
 * Execution progress of one agenda occurrence. An occurrence can finish without ever running.
 */
public enum AgendaOccurrenceProgress {

    /**
     * The occurrence has not started and has not ended.
     */
    PENDING,

    /**
     * The occurrence's action is the installed foreground run.
     */
    RUNNING,

    /**
     * The occurrence has ended, whether it started, and will not be attempted again.
     */
    FINISHED

}
