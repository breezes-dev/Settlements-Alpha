package dev.breezes.settlements.application.ai.execution;

/**
 * The kind of interaction whose target a run holds exclusively. Claims conflict only within one category, so a villager
 * petting an animal does not block another villager's interaction of a different category with it.
 */
public enum InteractionCategory {

    PETTING,
    DONATION,
    HEALING

}
