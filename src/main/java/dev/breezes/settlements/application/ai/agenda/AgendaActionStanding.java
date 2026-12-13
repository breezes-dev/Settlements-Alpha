package dev.breezes.settlements.application.ai.agenda;

/**
 * The single standing of an installed block's action at a given civil time. Day wire values are the constants'
 * ordinals, so adding, removing, or reordering constants changes the format.
 */
public enum AgendaActionStanding {

    /**
     * The block's start window contains no waking time.
     */
    OUTSIDE_WAKING_HOURS,

    /**
     * Installation skipped the block because its window was already over.
     */
    SKIPPED_AT_INSTALLATION,

    /**
     * The action has started and has not ended.
     */
    RUNNING,

    /**
     * The action has ended, regardless if it started.
     */
    ENDED,

    /**
     * The action has not started and the time is before the block's window.
     */
    UPCOMING,

    /**
     * The action has not started, the time is inside the block's window, and the block is current. The villager's
     * activity does not affect this standing.
     */
    WAITING,

    /**
     * An action still pending once its start window closes or while the window is open on an ahead or resolved
     * block. The window contains waking time and ends after installation.
     */
    AGENDA_BEHIND_THE_CLOCK

}
