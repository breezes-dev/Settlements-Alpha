package dev.breezes.settlements.application.ui.book.goods;

import dev.breezes.settlements.domain.inventory.BackpackEntry;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import java.util.Objects;

/**
 * A kind held in a villager's backpack. Compares by content and owns a copy of its representative stack.
 *
 * @param detailsOmitted whether the representative was sent with default components because its details exceeded
 *                       the byte limit or failed to encode
 */
public record VillagerPackKind(BackpackEntry entry, boolean detailsOmitted) {

    /**
     * @throws IllegalArgumentException if the representative is empty or its count is not 1, or the held count is less
     *                                  than 1
     */
    public VillagerPackKind {
        ItemStack representative = entry.representative();
        Validate.isTrue(!representative.isEmpty() && representative.getCount() == 1,
                "A pack kind's representative must be a non-empty stack of count 1");
        Validate.isTrue(entry.count() >= 1, "A pack kind's count must be at least 1: %s", entry.count());
        // Copy the representative so later changes to the source stack cannot alter this kind
        entry = new BackpackEntry(representative.copy(), entry.count());
    }

    @Override
    public boolean equals(Object other) {
        // Separate copies of the same representative must compare equal
        return other instanceof VillagerPackKind kind
                && this.detailsOmitted == kind.detailsOmitted
                && this.entry.count() == kind.entry.count()
                && ItemStack.isSameItemSameComponents(this.entry.representative(), kind.entry.representative());
    }

    @Override
    public int hashCode() {
        return Objects.hash(ItemStack.hashItemAndComponents(this.entry.representative()), this.entry.count(),
                this.detailsOmitted);
    }

}
