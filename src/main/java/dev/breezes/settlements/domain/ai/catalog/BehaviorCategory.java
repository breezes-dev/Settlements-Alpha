package dev.breezes.settlements.domain.ai.catalog;

/**
 * Broad classification of a behavior's purpose within a villager's daily routine.
 */
public enum BehaviorCategory {

    /**
     * Productive labor tied to the villager's profession (farming, smithing, enchanting).
     */
    WORK,

    /**
     * Interaction with other villagers (gossip, trading, cooperation).
     */
    SOCIAL,

    /**
     * Leisure and unstructured activity (wandering, relaxing, eating).
     */
    LEISURE,

    /**
     * Combat-oriented activities (fighting, defending, slaying).
     */
    COMBAT,
    ;

}
