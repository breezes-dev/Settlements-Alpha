package dev.breezes.settlements.presentation.ui.book.goods;

import dev.breezes.settlements.application.ui.book.goods.VillagerBelongingsSnapshot;
import dev.breezes.settlements.application.ui.book.goods.VillagerPackKind;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageBannerNode;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.presentation.ui.pages.PageIconRowNode;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageItemCell;
import dev.breezes.settlements.presentation.ui.pages.PageItemGridNode;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.presentation.ui.pages.PageTextLineNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Builder for the Belongings page. The purse row and pack grid keep their full height while loading so the page's
 * sections stay in place when the belongings arrive.
 */
@ClientSide
public final class BelongingsPageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.";
    private static final int PACK_ROWS = 6;
    private static final Set<VillagerBookFacts.Group> GROUPS_READ = Set.of(VillagerBookFacts.Group.BELONGINGS);

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return GROUPS_READ;
    }

    /**
     * Builds the page with the purse's value and the pack's cells when the belongings are present. While the
     * belongings are missing, the purse shows only its icon and label, and the grid stays blank.
     */
    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        VillagerBelongingsSnapshot belongings = facts.belongings();
        PageIconRowNode.PageIconRowNodeBuilder purseRow = PageIconRowNode.builder()
                .icon(new ItemStack(Items.EMERALD))
                .name(text("goods.purse"));
        PageItemGridNode.PageItemGridNodeBuilder packGrid = PageItemGridNode.builder()
                .declaredRows(PACK_ROWS)
                .scrollIdentity("belongings.pack")
                .cells(List.of());
        PageNode moreKindsLine = null;
        if (belongings != null) {
            NumberFormat countFormat = NumberFormat.getIntegerInstance(
                    Minecraft.getInstance().getLanguageManager().getJavaLocale());
            purseRow.value(Component.literal(countFormat.format(belongings.purseEmeralds())))
                    .valueInk(PageInks.PRIMARY);
            List<PageItemCell> cells = new ArrayList<>();
            for (VillagerPackKind kind : belongings.kinds()) {
                cells.add(createPackCell(kind, countFormat));
            }
            packGrid.cells(cells);
            if (cells.isEmpty() && belongings.kindsLeftOut() == 0) {
                packGrid.emptyText(text("goods.pack.empty"));
            }
            if (belongings.kindsLeftOut() > 0) {
                moreKindsLine = PageTextLineNode.builder()
                        .text(Component.translatable(KEY_PREFIX + "goods.pack.more_kinds",
                                countFormat.format(belongings.kindsLeftOut())))
                        .ink(PageInks.SECONDARY)
                        .left(PageColumn.TEXT_LEFT)
                        .roomWidth(PageColumn.ROW_CONTENT_RIGHT - PageColumn.TEXT_LEFT)
                        .build();
            }
        }
        PageStackNode.Builder page = PageStackNode.startingWith(new PageRuledHeadingNode(text("goods.belongings")))
                .thenAfterGap(2, purseRow.build())
                .thenAfterGap(6, new PageBannerNode(text("goods.banner.pack")))
                .thenAfterGap(2, packGrid.build());
        if (moreKindsLine != null) {
            // Keep the omitted-kind count visible at every scroll position without changing the grid's height
            page.thenAfterGap(2, moreKindsLine);
        }
        return page.build();
    }

    /**
     * Creates a cell for one pack kind with its representative stack as the hover item. It adds a tooltip line with
     * the exact count when it exceeds the printed limit, then a line if the stack's details were omitted. Its
     * narration gives the item's name and exact count.
     */
    private static PageItemCell createPackCell(@Nonnull VillagerPackKind kind, @Nonnull NumberFormat countFormat) {
        ItemStack stack = kind.entry().representative();
        int count = kind.entry().count();
        String exactCount = countFormat.format(count);
        MutableComponent hoverText = null;
        if (count > PageItemCell.LARGEST_PRINTED_COUNT) {
            hoverText = Component.translatable(KEY_PREFIX + "goods.pack.held", exactCount);
        }
        if (kind.detailsOmitted()) {
            if (hoverText == null) {
                hoverText = Component.empty();
            } else {
                hoverText.append("\n");
            }
            hoverText.append(text("goods.pack.too_detailed"));
        }
        PageHit hit = PageHit.builder()
                .hoverItem(stack)
                .hoverText(hoverText)
                .narration(Component.translatable(KEY_PREFIX + "narration.item_with_count", stack.getHoverName(),
                        exactCount))
                .build();
        return PageItemCell.builder()
                .answer(new PageItemCell.ItemAnswer(stack, hit))
                .printedCount(count)
                .build();
    }

    private static Component text(@Nonnull String keySuffix) {
        return Component.translatable(KEY_PREFIX + keySuffix);
    }

}
