package dev.breezes.settlements.application.ui.book.goods;

import java.util.List;

/**
 * A display snapshot of what a villager offers and needs. Both lists are unmodifiable and compared in order.
 *
 * @param offers the offers in catalog order, with no null elements
 * @param needs  the needs in descending priority order, with no null elements
 */
public record VillagerSupplyDemandSnapshot(List<VillagerSellableOffer> offers, List<VillagerNeed> needs) {

    /**
     * @throws NullPointerException if offers, needs, or any element of either is null
     */
    public VillagerSupplyDemandSnapshot {
        offers = List.copyOf(offers);
        needs = List.copyOf(needs);
    }

}
