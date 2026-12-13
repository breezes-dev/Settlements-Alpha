package dev.breezes.settlements.application.ui.book.goods;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The wire limits for Goods snapshots.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerGoodsLimits {

    /**
     * The maximum number of pack kinds in one belongings snapshot.
     * This bounds packet size regardless of inventory size.
     */
    public static final int MAX_PACK_KINDS = 512;

    /**
     * The maximum number of offers in one supply and demand snapshot.
     */
    public static final int MAX_OFFERS = 256;

    /**
     * The maximum number of needs in one supply and demand snapshot.
     */
    public static final int MAX_NEEDS = 256;

    /**
     * The maximum number of choices in one need.
     */
    public static final int MAX_NEED_CHOICES = 32;

}
