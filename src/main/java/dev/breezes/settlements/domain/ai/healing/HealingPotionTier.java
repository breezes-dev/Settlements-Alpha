package dev.breezes.settlements.domain.ai.healing;

import lombok.AllArgsConstructor;

import javax.annotation.Nullable;
import java.util.function.Predicate;

/**
 * The potion strengths a healer may throw, declared best first.
 */
@AllArgsConstructor
public enum HealingPotionTier {

    REGENERATION(5),
    STRONG_HEALING(4),
    HEALING(1);

    private final int requiredExpertiseLevel;

    /**
     * Returns whether a healer of the expertise level may throw this tier at a target. Regeneration is never thrown
     * at a target that already regenerates.
     */
    public boolean isAllowed(int expertiseLevel, boolean targetHasRegeneration) {
        if (this == REGENERATION && targetHasRegeneration) {
            return false;
        }
        return expertiseLevel >= this.requiredExpertiseLevel;
    }

    /**
     * Returns the best allowed tier the healer can supply, falling back to a lower allowed tier when the best one is
     * unavailable, or null when it can supply none.
     */
    @Nullable
    public static HealingPotionTier choose(int expertiseLevel,
                                           boolean targetHasRegeneration,
                                           Predicate<HealingPotionTier> isSupplied) {
        for (HealingPotionTier tier : values()) {
            if (tier.isAllowed(expertiseLevel, targetHasRegeneration) && isSupplied.test(tier)) {
                return tier;
            }
        }
        return null;
    }

}
