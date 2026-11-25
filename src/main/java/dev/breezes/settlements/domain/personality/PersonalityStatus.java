package dev.breezes.settlements.domain.personality;

/**
 * Lifecycle status of a villager's SIS-authored {@link VillagerPersonality}.
 */
public enum PersonalityStatus {

    /**
     * Not yet generated. The default for every freshly spawned villager, and the state the persona sweep scans for.
     */
    PENDING,

    /**
     * Generated: the character sketch, phrasing, and delivery are all present.
     */
    READY,

}
