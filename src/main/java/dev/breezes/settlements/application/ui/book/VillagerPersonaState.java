package dev.breezes.settlements.application.ui.book;

/**
 * Availability of a villager's character sketch and whether generation is enabled while the sketch is absent.
 */
public enum VillagerPersonaState {

    /**
     * The sketch is written, whether persona generation is currently enabled.
     */
    WRITTEN,

    /**
     * The sketch is absent and persona generation is enabled, so a sketch can still be produced.
     */
    FORMING,

    /**
     * The sketch is absent and persona generation is disabled. A sketch requires generation to be enabled again.
     */
    OFF

}
