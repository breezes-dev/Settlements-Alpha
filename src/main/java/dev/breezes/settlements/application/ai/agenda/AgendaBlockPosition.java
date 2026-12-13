package dev.breezes.settlements.application.ai.agenda;

/**
 * The activation or resolution state of an installed agenda block. Day wire values are the constants' ordinals,
 * so adding, removing, or reordering constants changes the format.
 */
public enum AgendaBlockPosition {

    /**
     * The block is unresolved and has yet to become current.
     */
    AHEAD,

    /**
     * The block has become current and is still unresolved.
     */
    CURRENT,

    /**
     * The agenda has processed the end of the block's window or skipped it at installation. Its action may still be
     * running.
     */
    RESOLVED

}
