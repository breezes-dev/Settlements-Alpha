package dev.breezes.settlements.domain.ai.situational;

/**
 * Priority tiers of situational rules, declared from highest to lowest.
 */
public enum SituationalTier {

    EMERGENCY,
    DUTY,
    REACTIVE,
    OPPORTUNISTIC;

    /**
     * Returns whether this tier has strictly higher priority than the other.
     */
    public boolean isAbove(SituationalTier other) {
        return this.compareTo(other) < 0;
    }

}
