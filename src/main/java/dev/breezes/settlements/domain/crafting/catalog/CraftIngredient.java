package dev.breezes.settlements.domain.crafting.catalog;

import dev.breezes.settlements.domain.economy.catalog.ItemMatch;

/**
 * Required input of a {@link CraftRecipe}.
 */
public record CraftIngredient(
        ItemMatch match,
        int count
) {

    public CraftIngredient {
        if (count < 1) {
            throw new IllegalArgumentException("Craft ingredient count must be at least 1");
        }
    }

}
