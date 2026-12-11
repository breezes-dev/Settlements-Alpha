package dev.breezes.settlements.application.ui.book;

import dev.breezes.settlements.application.hunger.HungerConfig;

import javax.annotation.Nonnull;

/**
 * How a villager's hunger reads to a player, decided on the server so the client holds no hunger thresholds.
 */
public enum VillagerHungerCategory {

    WELL_FED,
    HUNGRY,
    STARVING;

    /**
     * The hunger category at the supplied hunger level. Values below the effect-start threshold are STARVING.
     * Remaining values are HUNGRY through the eat-priority threshold, inclusive, and WELL_FED above it.
     */
    public static VillagerHungerCategory categorize(float hunger, @Nonnull HungerConfig hungerConfig) {
        // Starving takes precedence at inverted thresholds so the category matches where hunger effects apply
        if (hunger < hungerConfig.effectStartThreshold()) {
            return STARVING;
        }
        if (hunger <= hungerConfig.eatPriorityThreshold()) {
            return HUNGRY;
        }
        return WELL_FED;
    }

}
