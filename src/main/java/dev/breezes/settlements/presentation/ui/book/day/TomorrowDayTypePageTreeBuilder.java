package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlot;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlotNode;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import java.util.Set;

/**
 * Builds Tomorrow's left page: the heading "Tomorrow" over the day-type picture slot, which draws its dashed outline.
 */
@ClientSide
public final class TomorrowDayTypePageTreeBuilder implements NodeTreePage.TreeBuilder {

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return Set.of();
    }

    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        return PageStackNode.startingWith(
                        new PageRuledHeadingNode(Component.translatable("ui.settlements.book.spread.tomorrow")))
                .thenAfterGap(PageDecorationSlot.DAY_TYPE.getTop() - DayAgendaRowNodes.HEADING_BOTTOM,
                        new PageDecorationSlotNode(PageDecorationSlot.DAY_TYPE, null))
                .build();
    }

}
