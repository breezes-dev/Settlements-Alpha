package dev.breezes.settlements.application.ui.book.goods;

import dev.breezes.settlements.application.economy.VillagerWallet;
import dev.breezes.settlements.application.economy.demand.ActiveDemand;
import dev.breezes.settlements.application.economy.demand.DemandEvaluator;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.economy.catalog.ItemMatches;
import dev.breezes.settlements.domain.economy.catalog.OfferEntry;
import dev.breezes.settlements.domain.economy.catalog.TradeCatalogRegistry;
import dev.breezes.settlements.domain.inventory.BackpackEntry;
import dev.breezes.settlements.domain.inventory.VillagerInventory;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.CustomLog;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Builder for a villager's Goods snapshots. Confined to the server thread.
 */
@ServerSide
@CustomLog
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerGoodsSnapshotBuilder {

    private final VillagerWallet wallet;
    private final TradeCatalogRegistry tradeCatalogRegistry;
    private final DemandEvaluator demandEvaluator;

    /**
     * Builds a belongings snapshot with pack kinds in display order, keeping at most
     * {@link VillagerGoodsLimits#MAX_PACK_KINDS} kinds.
     */
    public VillagerBelongingsSnapshot buildBelongings(@Nonnull BaseVillager villager) {
        int purseEmeralds = this.wallet.getBalance(villager);
        List<BackpackEntry> entries = villager.getSettlementsInventory().entries();
        VillagerBelongingsSnapshot snapshot = buildBelongingsInDisplayOrder(purseEmeralds, entries,
                VillagerGoodsLimits.MAX_PACK_KINDS);

        if (snapshot.kindsLeftOut() > 0) {
            log.warn("Trimmed the pack of villagerEntityId={} to {} of {} kinds",
                    villager.getId(), snapshot.kinds().size(), entries.size());
        }

        return snapshot;
    }

    /**
     * Builds a belongings snapshot in item registry order, then by component hash for variants of the same item.
     * Keeps at most maxKinds and counts the rest as omitted.
     * Component hashes are stable within a run and may change after a restart.
     *
     * @param maxKinds the maximum number of kinds to retain, at least zero
     */
    static VillagerBelongingsSnapshot buildBelongingsInDisplayOrder(int purseEmeralds,
                                                                    List<BackpackEntry> entries,
                                                                    int maxKinds) {
        List<BackpackEntry> ordered = new ArrayList<>(entries);
        // Keep counts out of the sort key so a count change alone cannot move a kind
        ordered.sort(Comparator
                .comparingInt((BackpackEntry entry) -> BuiltInRegistries.ITEM.getId(entry.representative().getItem()))
                .thenComparingInt(entry -> entry.representative().getComponents().hashCode()));

        int keptCount = Math.min(ordered.size(), maxKinds);
        List<VillagerPackKind> kinds = new ArrayList<>(keptCount);
        for (BackpackEntry entry : ordered.subList(0, keptCount)) {
            kinds.add(new VillagerPackKind(entry, false));
        }

        return VillagerBelongingsSnapshot.builder()
                .purseEmeralds(purseEmeralds)
                .kinds(kinds)
                .kindsLeftOut(ordered.size() - keptCount)
                .build();
    }

    /**
     * Builds a snapshot of the villager's offers in catalog order and catalog shortfalls in descending priority order.
     * Each offer includes how many items the villager can sell now. Omits offers and needs that match no items and
     * trims each list to its limit in {@link VillagerGoodsLimits}.
     */
    public VillagerSupplyDemandSnapshot buildSupplyDemand(@Nonnull BaseVillager villager) {
        VillagerInventory inventory = villager.getSettlementsInventory();
        List<OfferEntry> catalogOffers = this.tradeCatalogRegistry.offersFor(villager.getProfession());
        List<VillagerSellableOffer> offers = buildSellableOffers(catalogOffers, inventory.entries(), inventory::count);
        List<VillagerNeed> needs = buildNeedsFromShortfalls(this.demandEvaluator.resolveCatalogShortfalls(villager));

        return new VillagerSupplyDemandSnapshot(
                trimmedToLimit(offers, VillagerGoodsLimits.MAX_OFFERS, "offers", villager.getId()),
                trimmedToLimit(needs, VillagerGoodsLimits.MAX_NEEDS, "needs", villager.getId()));
    }

    /**
     * A view of the first limit elements, or the original list when it fits. Logs a warning when it trims.
     *
     * @param limit the maximum number of elements to retain, at least 0
     */
    static <T> List<T> trimmedToLimit(List<T> list, int limit, String listName, int villagerEntityId) {
        if (list.size() <= limit) {
            return list;
        }
        log.warn("Trimmed the {} of villagerEntityId={} to {} of {}", listName, villagerEntityId, limit, list.size());
        return list.subList(0, limit);
    }

    /**
     * Offers that match at least one item, in the given order, with the quantity each can sell in whole bundles.
     * The quantity sums the sellable stock of each matching item after applying the keep and bundle size to that item.
     *
     * @param heldCountOf the villager's count of one concrete item, across all its variants
     */
    static List<VillagerSellableOffer> buildSellableOffers(List<OfferEntry> offers,
                                                           List<BackpackEntry> backpackEntries,
                                                           ToIntFunction<Item> heldCountOf) {
        List<VillagerSellableOffer> sellable = new ArrayList<>(offers.size());
        for (OfferEntry offer : offers) {
            if (!matchesAnyItem(offer.match())) {
                continue;
            }
            sellable.add(VillagerSellableOffer.builder()
                    .match(offer.match())
                    .sellableNow(countSellableItems(offer, backpackEntries, heldCountOf))
                    .build());
        }
        return sellable;
    }

    /**
     * Saturates at {@link Integer#MAX_VALUE}.
     */
    private static int countSellableItems(OfferEntry offer,
                                          List<BackpackEntry> backpackEntries,
                                          ToIntFunction<Item> heldCountOf) {
        Set<Item> heldItemsOffered = new LinkedHashSet<>();
        for (BackpackEntry entry : backpackEntries) {
            if (ItemMatches.test(offer.match(), entry.representative())) {
                heldItemsOffered.add(entry.representative().getItem());
            }
        }

        // Each item's count fits an int, but a tag's sum over several items may not
        long sellableNow = 0;
        for (Item item : heldItemsOffered) {
            sellableNow += offer.sellableCount(heldCountOf.applyAsInt(item));
        }
        return (int) Math.min(sellableNow, Integer.MAX_VALUE);
    }

    /**
     * One need per demand that matches an item, in the given order. Each need retains the demand's shortfall.
     */
    static List<VillagerNeed> buildNeedsFromShortfalls(List<ActiveDemand> demands) {
        List<VillagerNeed> needs = new ArrayList<>(demands.size());
        for (ActiveDemand demand : demands) {
            VillagerNeed need = buildNeedFromChoices(List.of(demand.match()), demand.desiredCount(),
                    VillagerGoodsLimits.MAX_NEED_CHOICES);
            if (need != null) {
                needs.add(need);
            }
        }
        return needs;
    }

    /**
     * Builds a need from the first matching choices up to maxChoices. Returns null when no choice matches an item.
     *
     * @param shortfall  the known shortfall, at least 1, or null when unknown
     * @param maxChoices the maximum number of choices to retain, at least 1
     */
    @Nullable
    static VillagerNeed buildNeedFromChoices(List<ItemMatch> choices, @Nullable Integer shortfall, int maxChoices) {
        List<ItemMatch> withItems = choices.stream().filter(VillagerGoodsSnapshotBuilder::matchesAnyItem).toList();
        // A need with no matching items can never be met
        if (withItems.isEmpty()) {
            return null;
        }
        if (withItems.size() > maxChoices) {
            log.warn("Trimmed a need to {} of {} choices", maxChoices, withItems.size());
            withItems = withItems.subList(0, maxChoices);
        }
        return VillagerNeed.builder()
                .choices(withItems)
                .shortfall(shortfall)
                .build();
    }

    /**
     * Whether the server's item registry has an item other than air that the match names: the item itself, or an item
     * in the tag. A trade never matches air, since its stack is empty.
     */
    static boolean matchesAnyItem(ItemMatch match) {
        return switch (match) {
            case ItemMatch.ItemRef itemRef ->
                    BuiltInRegistries.ITEM.getOptional(itemRef.id()).filter(item -> item != Items.AIR).isPresent();
            case ItemMatch.TagRef tagRef -> BuiltInRegistries.ITEM.getTag(tagRef.tag())
                    .map(items -> items.stream().anyMatch(holder -> holder.value() != Items.AIR))
                    .orElse(false);
        };
    }

}
