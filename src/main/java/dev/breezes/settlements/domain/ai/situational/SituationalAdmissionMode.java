package dev.breezes.settlements.domain.ai.situational;

/**
 * When a situational rule may start its action relative to the villager's planned work.
 * A rule declares one mode, independently of its tier.
 */
public enum SituationalAdmissionMode {

    /**
     * The rule is considered only while the villager has free time.
     */
    WHEN_FREE,

    /**
     * The rule may compete with planned work, subject to plan protection and activity admission.
     */
    MAY_INTERRUPT

}
