package dev.breezes.settlements.application.ui.book.goods;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

import java.util.List;

/**
 * A display snapshot of a villager's belongings. Its list is unmodifiable, and equality is sensitive to display order.
 *
 * @param purseEmeralds the nonnegative number of emeralds in the purse
 * @param kinds         the pack's kinds in display order, with no null elements
 * @param kindsLeftOut  the nonnegative number of kinds beyond the list limit
 */
@Builder
public record VillagerBelongingsSnapshot(int purseEmeralds, List<VillagerPackKind> kinds, int kindsLeftOut) {

    /**
     * @throws IllegalArgumentException if purseEmeralds or kindsLeftOut is negative
     * @throws NullPointerException     if kinds or any of its elements is null
     */
    public VillagerBelongingsSnapshot {
        Validate.isTrue(purseEmeralds >= 0, "purseEmeralds must be at least 0: %s", purseEmeralds);
        Validate.isTrue(kindsLeftOut >= 0, "kindsLeftOut must be at least 0: %s", kindsLeftOut);
        kinds = List.copyOf(kinds);
    }

}
