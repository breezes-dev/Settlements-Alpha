package dev.breezes.settlements.application.economy.demand;

import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import lombok.Builder;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * A villager's request for a target quantity of an item. Stock from different matches cannot be added together.
 *
 * @param alternatives other matches that can satisfy the request, or an empty list
 * @param desiredCount the positive total to hold, including items already in stock
 */
@Builder
public record DemandSignal(
        ItemMatch match,
        List<ItemMatch> alternatives,
        int desiredCount,
        int priorityBoost,
        @Nullable Integer pricePerUnitOverride,
        String source,
        long createdGameTime,
        long lastTouchedGameTime
) {

    public DemandSignal {
        alternatives = List.copyOf(alternatives);
        if (desiredCount <= 0) {
            throw new IllegalArgumentException("DemandSignal desiredCount must be positive");
        }
        if (priorityBoost < 0) {
            throw new IllegalArgumentException("DemandSignal priorityBoost must be non-negative");
        }
        if (pricePerUnitOverride != null && pricePerUnitOverride <= 0) {
            throw new IllegalArgumentException("DemandSignal pricePerUnitOverride must be positive when present");
        }
        if (source.isBlank()) {
            throw new IllegalArgumentException("DemandSignal source must not be blank");
        }
    }

    /**
     * The number of additional items needed for the primary match. Zero if that match or any one alternative
     * already meets the target.
     *
     * @param stockCountForMatch a function that supplies the nonnegative stock count for each match
     */
    public int missingCount(@Nonnull ToIntFunction<ItemMatch> stockCountForMatch) {
        for (ItemMatch alternative : this.alternatives) {
            if (stockCountForMatch.applyAsInt(alternative) >= this.desiredCount) {
                return 0;
            }
        }
        return Math.max(this.desiredCount - stockCountForMatch.applyAsInt(this.match), 0);
    }

}
