package dev.breezes.settlements.presentation.ui.book.goods;

import dev.breezes.settlements.application.ui.book.goods.VillagerNeed;
import dev.breezes.settlements.application.ui.book.goods.VillagerSellableOffer;
import dev.breezes.settlements.application.ui.book.goods.VillagerSupplyDemandSnapshot;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageBannerNode;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.presentation.ui.pages.PageItemCell;
import dev.breezes.settlements.presentation.ui.pages.PageItemGridNode;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Builder for the Sells and Needs page. Both grids keep their full height while supply and demand facts are missing,
 * so the page's sections stay in place when those facts arrive.
 */
@ClientSide
public final class SellsAndNeedsPageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.";
    private static final int OFFER_ROWS = 3;
    private static final int NEED_ROWS = 4;
    private static final Set<VillagerBookFacts.Group> GROUPS_READ = Set.of(VillagerBookFacts.Group.SUPPLY_DEMAND);

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return GROUPS_READ;
    }

    @Override
    public boolean dependsOnItemTags() {
        return true;
    }

    /**
     * Builds the page with offer and need cells from the supply and demand facts. Each grid shows its empty-state
     * text when those facts are present and it has no cells. Both grids stay blank while the facts are missing.
     */
    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        VillagerSupplyDemandSnapshot supplyDemand = facts.supplyDemand();
        PageItemGridNode.PageItemGridNodeBuilder offerGrid = PageItemGridNode.builder()
                .declaredRows(OFFER_ROWS)
                .scrollIdentity("sells.offers")
                .cells(List.of());
        PageItemGridNode.PageItemGridNodeBuilder needGrid = PageItemGridNode.builder()
                .declaredRows(NEED_ROWS)
                .scrollIdentity("needs.needs")
                .cells(List.of());
        if (supplyDemand != null) {
            NumberFormat countFormat = NumberFormat.getIntegerInstance(
                    Minecraft.getInstance().getLanguageManager().getJavaLocale());
            List<PageItemCell> offerCells = new ArrayList<>();
            for (VillagerSellableOffer offer : supplyDemand.offers()) {
                PageItemCell cell = createOfferCell(offer, countFormat);
                if (cell != null) {
                    offerCells.add(cell);
                }
            }
            List<PageItemCell> needCells = new ArrayList<>();
            for (VillagerNeed need : supplyDemand.needs()) {
                PageItemCell cell = createNeedCell(need, countFormat);
                if (cell != null) {
                    needCells.add(cell);
                }
            }
            offerGrid.cells(offerCells);
            needGrid.cells(needCells);
            if (offerCells.isEmpty()) {
                offerGrid.emptyText(text("goods.sells.none"));
            }
            if (needCells.isEmpty()) {
                needGrid.emptyText(text("goods.needs.none"));
            }
        }
        return PageStackNode.startingWith(new PageBannerNode(text("goods.banner.sells")))
                .thenAfterGap(2, offerGrid.build())
                .thenAfterGap(6, new PageBannerNode(text("goods.banner.needs")))
                .thenAfterGap(2, needGrid.build())
                .build();
    }

    /**
     * Creates a lit cell with the count the villager can sell now, or a ghosted cell without a count when the
     * villager can sell none. Returns null when the match has no items.
     */
    @Nullable
    private static PageItemCell createOfferCell(@Nonnull VillagerSellableOffer offer,
                                                @Nonnull NumberFormat countFormat) {
        ResolvedMatch match = resolveMatchForDisplay(offer.match());
        if (match == null) {
            return null;
        }
        if (offer.sellableNow() == 0) {
            return createCell(match, null, true, text("goods.sells.none_spare"),
                    Component.translatable(KEY_PREFIX + "goods.narration.none_spare", match.name()));
        }
        String exactCount = countFormat.format(offer.sellableNow());
        return createCell(match, offer.sellableNow(), false,
                Component.translatable(KEY_PREFIX + "goods.sells.can_sell", exactCount),
                Component.translatable(KEY_PREFIX + "goods.narration.can_sell", match.name(), exactCount));
    }

    /**
     * Creates a need cell that is always lit. Returns null when the need has several choices or its match has no
     * items. A need with an unknown shortfall prints no count, gives no status, and narrates only its name.
     */
    @Nullable
    private static PageItemCell createNeedCell(@Nonnull VillagerNeed need, @Nonnull NumberFormat countFormat) {
        if (need.choices().size() > 1) {
            // TODO: name the choices in one cell so the need does not appear to require every choice
            return null;
        }
        ItemMatch choice = need.choices().getFirst();
        ResolvedMatch match = resolveMatchForDisplay(choice);
        if (match == null) {
            return null;
        }
        Integer shortfall = need.shortfall();
        if (shortfall == null) {
            return createCell(match, null, false, null, match.name());
        }
        String exactShortfall = countFormat.format(shortfall);
        if (match.tag() == null) {
            return createCell(match, shortfall, false,
                    Component.translatable(KEY_PREFIX + "goods.needs.more", exactShortfall),
                    Component.translatable(KEY_PREFIX + "goods.narration.needs_more", match.name(), exactShortfall));
        }
        return createCell(match, shortfall, false,
                Component.translatable(KEY_PREFIX + "goods.needs.more_any_mix", exactShortfall),
                Component.translatable(KEY_PREFIX + "goods.narration.needs_more_any_mix", match.name(),
                        exactShortfall));
    }

    /**
     * Creates a cell with one hover answer per item, appending any status to the item's tooltip. A tag cell cycles
     * through the client's tag members in order, places the group line before any status, and shares one narration
     * across its items.
     */
    private static PageItemCell createCell(@Nonnull ResolvedMatch match,
                                           @Nullable Integer printedCount,
                                           boolean ghosted,
                                           @Nullable Component status,
                                           @Nonnull Component narration) {
        Component hoverText = status;
        Component advancedHoverText = null;
        if (match.tag() != null) {
            MutableComponent groupedHoverText = Component.translatable(KEY_PREFIX + "goods.group.any_of",
                    match.name());
            if (status != null) {
                groupedHoverText.append("\n").append(status);
            }
            hoverText = groupedHoverText;
            advancedHoverText = Component.literal("#" + match.tag().location());
        }
        PageItemCell.PageItemCellBuilder cell = PageItemCell.builder()
                .group(match.tag() != null)
                .printedCount(printedCount)
                .ghosted(ghosted);
        for (ItemStack stack : match.stacks()) {
            PageHit hit = PageHit.builder()
                    .hoverItem(stack)
                    .hoverText(hoverText)
                    .advancedHoverText(advancedHoverText)
                    .narration(narration)
                    .build();
            cell.answer(new PageItemCell.ItemAnswer(stack, hit));
        }
        return cell.build();
    }

    /**
     * Resolves the match against the client's registries: an item by its id, and a tag by the client's copy of it in
     * its order. An item whose new stack is empty, such as air, is left out. Returns null when the match has no items.
     */
    @Nullable
    private static ResolvedMatch resolveMatchForDisplay(@Nonnull ItemMatch match) {
        switch (match) {
            case ItemMatch.ItemRef itemRef -> {
                ItemStack stack = BuiltInRegistries.ITEM.getOptional(itemRef.id())
                        .map(ItemStack::new)
                        .orElse(ItemStack.EMPTY);
                if (stack.isEmpty()) {
                    return null;
                }
                return new ResolvedMatch(List.of(stack), stack.getHoverName(), null);
            }
            case ItemMatch.TagRef tagRef -> {
                TagKey<Item> tag = tagRef.tag();
                List<ItemStack> stacks = new ArrayList<>();
                for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
                    // A datapack can list air in a tag, and an item's own load hook can empty its new stack
                    ItemStack stack = new ItemStack(item.value());
                    if (!stack.isEmpty()) {
                        stacks.add(stack);
                    }
                }
                if (stacks.isEmpty()) {
                    return null;
                }
                Component name = Component.translatableWithFallback(Tags.getTagTranslationKey(tag),
                        "#" + tag.location());
                return new ResolvedMatch(stacks, name, tag);
            }
        }
    }

    private static Component text(@Nonnull String keySuffix) {
        return Component.translatable(KEY_PREFIX + keySuffix);
    }

    /**
     * An item match resolved on the client.
     *
     * @param stacks at least one item stack, in match order
     * @param name   the item's hover name or the tag's translated name with its prefixed ID as fallback
     * @param tag    the matched tag, or null for a match by item ID
     */
    private record ResolvedMatch(List<ItemStack> stacks, Component name, @Nullable TagKey<Item> tag) {

    }

}
