package dev.breezes.settlements.application.economy.demand;

import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import lombok.Builder;

@Builder
public record ActiveDemand(
        ItemMatch match,
        int desiredCount,
        int priority,
        int basePricePerUnit
) {

    public ActiveDemand {
        if (desiredCount <= 0) {
            throw new IllegalArgumentException("ActiveDemand desiredCount must be positive");
        }
        if (priority < 0) {
            throw new IllegalArgumentException("ActiveDemand priority must be non-negative");
        }
        if (basePricePerUnit <= 0) {
            throw new IllegalArgumentException("ActiveDemand basePricePerUnit must be positive");
        }
    }

}
