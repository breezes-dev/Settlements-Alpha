package dev.breezes.settlements.domain.economy.catalog;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OfferEntryTest {

    private static final int BUNDLE_SIZE = 4;
    private static final int KEEP = 20;

    private static OfferEntry offerEntry(int bundleSize, int surplusThreshold) {
        return OfferEntry.builder()
                .id("test_offer")
                .match(new ItemMatch.ItemRef(ResourceLocation.parse("minecraft:bread")))
                .bundleSize(bundleSize)
                .basePrice(1)
                .priceJitter(0)
                .surplusThreshold(surplusThreshold)
                .build();
    }

    @Test
    void sellableCount_returnsNothing_whenHeldBelowKeep() {
        // Arrange
        OfferEntry offer = offerEntry(BUNDLE_SIZE, KEEP);

        // Act
        int sellable = offer.sellableCount(KEEP - 1);

        // Assert
        assertEquals(0, sellable);
    }

    @Test
    void sellableCount_returnsNothing_whenHeldBelowKeepByMoreThanABundle() {
        // Arrange
        OfferEntry offer = offerEntry(BUNDLE_SIZE, KEEP);

        // Act
        int sellable = offer.sellableCount(KEEP - 3 * BUNDLE_SIZE);

        // Assert
        assertEquals(0, sellable);
    }

    @Test
    void sellableCount_returnsNothing_whenHeldIsKeepPlusABundleLessOne() {
        // Arrange
        OfferEntry offer = offerEntry(BUNDLE_SIZE, KEEP);

        // Act
        int sellable = offer.sellableCount(KEEP + BUNDLE_SIZE - 1);

        // Assert
        assertEquals(0, sellable);
    }

    @Test
    void sellableCount_returnsOneBundle_whenHeldIsExactlyKeepPlusABundle() {
        // Arrange
        OfferEntry offer = offerEntry(BUNDLE_SIZE, KEEP);

        // Act
        int sellable = offer.sellableCount(KEEP + BUNDLE_SIZE);

        // Assert
        assertEquals(BUNDLE_SIZE, sellable);
    }

    @Test
    void sellableCount_returnsWholeBundlesOnly_whenAboveKeepWithRemainder() {
        // Arrange
        OfferEntry offer = offerEntry(BUNDLE_SIZE, KEEP);

        // Act
        int sellable = offer.sellableCount(KEEP + 3 * BUNDLE_SIZE + BUNDLE_SIZE - 1);

        // Assert
        assertEquals(3 * BUNDLE_SIZE, sellable);
    }

    @Test
    void sellableCount_rejectsNegativeHeldCount() {
        // Arrange
        OfferEntry offer = offerEntry(BUNDLE_SIZE, KEEP);

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> offer.sellableCount(-1));
    }

    @Test
    void construction_rejectsZeroBundleSize() {
        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> offerEntry(0, KEEP));
    }

    @Test
    void construction_rejectsNegativeKeep() {
        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> offerEntry(BUNDLE_SIZE, -1));
    }

}
