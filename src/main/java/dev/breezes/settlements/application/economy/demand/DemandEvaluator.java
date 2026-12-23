package dev.breezes.settlements.application.economy.demand;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.economy.catalog.DemandEntry;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.economy.catalog.TradeCatalogRegistry;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import javax.annotation.Nonnull;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class DemandEvaluator {

    public static final int DEFAULT_BASE_PRICE_PER_UNIT = 4;

    private final TradeCatalogRegistry tradeCatalogRegistry;
    private final DemandSignalService demandSignalService;

    /**
     * What the villager still needs, from its profession's catalog and its open requests, in descending priority order.
     * Each desired count is how many more items it needs beyond the ones it holds. When both sources specify the
     * same match, the larger shortfall applies. Removes stale and satisfied requests from the villager.
     */
    // TODO: efficiency optimization. This can likely be optimized
    public List<ActiveDemand> resolve(@Nonnull BaseVillager villager) {
        long currentGameTime = villager.level().getGameTime();
        VillagerProfessionKey profession = villager.getProfession();

        List<DemandEntry> staticDemands = this.tradeCatalogRegistry.demandsFor(profession);
        Map<ItemMatch, ActiveDemand> activeByMatch = this.resolveCatalogShortfallsByMatch(villager, staticDemands);
        Map<ItemMatch, DemandEntry> staticDemandByMatch = new LinkedHashMap<>();
        for (DemandEntry demand : staticDemands) {
            staticDemandByMatch.put(demand.match(), demand);
        }

        DemandSignalSet openSignals = this.demandSignalService.pruneAndGetOpenSignals(villager, currentGameTime);
        for (DemandSignal signal : openSignals.entries()) {
            int missingCount = signal.missingCount(match -> countMatchingInventory(villager, match));
            DemandEntry staticDemand = staticDemandByMatch.get(signal.match());
            if (staticDemand != null) {
                int currentCount = countMatchingInventory(villager, staticDemand.match());
                int shortfall = Math.max(staticDemand.desiredMinCount() - currentCount, 0);
                int desiredCount = Math.max(shortfall, missingCount);
                activeByMatch.put(signal.match(), ActiveDemand.builder()
                        .match(signal.match())
                        .desiredCount(desiredCount)
                        .priority(staticDemand.basePriority() + signal.priorityBoost())
                        .basePricePerUnit(signal.pricePerUnitOverride() != null ? signal.pricePerUnitOverride() : staticDemand.basePricePerUnit())
                        .build());
                continue;
            }

            activeByMatch.put(signal.match(), ActiveDemand.builder()
                    .match(signal.match())
                    .desiredCount(missingCount)
                    .priority(signal.priorityBoost())
                    .basePricePerUnit(signal.pricePerUnitOverride() != null ? signal.pricePerUnitOverride() : DEFAULT_BASE_PRICE_PER_UNIT)
                    .build());
        }

        return activeByMatch.values().stream()
                .sorted(Comparator.comparingInt(ActiveDemand::priority).reversed())
                .toList();
    }

    /**
     * Shortfalls for the profession's catalog demands, including shared stock, in descending priority order with ties
     * in catalog order. Each desired count is the shortfall. Uses only catalog demands and backpack counts, leaving
     * behavior demand signals untouched.
     */
    public List<ActiveDemand> resolveCatalogShortfalls(@Nonnull BaseVillager villager) {
        List<DemandEntry> staticDemands = this.tradeCatalogRegistry.demandsFor(villager.getProfession());
        return this.resolveCatalogShortfallsByMatch(villager, staticDemands).values().stream()
                .sorted(Comparator.comparingInt(ActiveDemand::priority).reversed())
                .toList();
    }

    private Map<ItemMatch, ActiveDemand> resolveCatalogShortfallsByMatch(BaseVillager villager,
                                                                         List<DemandEntry> staticDemands) {
        Map<ItemMatch, ActiveDemand> shortfallByMatch = new LinkedHashMap<>();
        for (DemandEntry demand : staticDemands) {
            int currentCount = countMatchingInventory(villager, demand.match());
            int shortfall = Math.max(demand.desiredMinCount() - currentCount, 0);
            if (shortfall == 0) {
                continue;
            }

            shortfallByMatch.put(demand.match(), ActiveDemand.builder()
                    .match(demand.match())
                    .desiredCount(shortfall)
                    .priority(demand.basePriority())
                    .basePricePerUnit(demand.basePricePerUnit())
                    .build());
        }
        return shortfallByMatch;
    }

    private static int countMatchingInventory(@Nonnull BaseVillager villager, @Nonnull ItemMatch match) {
        return villager.getSettlementsInventory().countMatching(match);
    }

}
