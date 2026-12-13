package dev.breezes.settlements.domain.economy.catalog;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

/**
 * Read-only projection of a {@link StockPolicy} offer facet. Construction rejects a non-positive bundle size or base
 * price and a negative surplus threshold or price jitter.
 */
@Builder
public record OfferEntry(
        String id,
        ItemMatch match,
        int bundleSize,
        int basePrice,
        int priceJitter,
        int surplusThreshold
) {

    public OfferEntry {
        Validate.isTrue(bundleSize > 0, "Offer bundleSize must be positive: %d", bundleSize);
        Validate.isTrue(basePrice > 0, "Offer basePrice must be positive: %d", basePrice);
        Validate.isTrue(priceJitter >= 0, "Offer priceJitter must be non-negative: %d", priceJitter);
        Validate.isTrue(surplusThreshold >= 0, "Offer surplusThreshold must be non-negative: %d", surplusThreshold);
    }

    /**
     * Returns how many of one concrete item a sale could hand over now: whole bundles only, leaving the seller
     * at least its surplus threshold. Returns 0 when the seller holds less than the surplus threshold plus one bundle.
     *
     * @param heldCount the seller's count of a single concrete item, not a pooled count across several items
     * @throws IllegalArgumentException if heldCount is negative
     */
    public int sellableCount(int heldCount) {
        Validate.isTrue(heldCount >= 0, "heldCount must be non-negative: %d", heldCount);
        int aboveThreshold = Math.max(0, heldCount - this.surplusThreshold);
        return aboveThreshold / this.bundleSize * this.bundleSize;
    }

}
