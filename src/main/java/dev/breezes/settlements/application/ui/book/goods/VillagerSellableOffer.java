package dev.breezes.settlements.application.ui.book.goods;

import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

/**
 * A villager's catalog offer with its current sellable quantity.
 *
 * @param match       what the offer sells
 * @param sellableNow the nonnegative number of items the villager can sell, 0 when no whole bundle is available
 */
@Builder
public record VillagerSellableOffer(ItemMatch match, int sellableNow) {

    /**
     * @throws IllegalArgumentException if sellableNow is negative
     * @throws NullPointerException     if match is null
     */
    public VillagerSellableOffer {
        Validate.notNull(match, "match must not be null");
        Validate.isTrue(sellableNow >= 0, "sellableNow must be at least 0: %s", sellableNow);
    }

}
