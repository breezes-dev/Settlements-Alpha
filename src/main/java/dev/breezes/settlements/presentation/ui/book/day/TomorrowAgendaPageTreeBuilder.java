package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;

import javax.annotation.Nonnull;
import java.util.Set;

/**
 * Builds Tomorrow's right page: the ruled heading, naming the staged plan day's type, over that plan's static agenda,
 * which runs to the column's foot since the page carries no arrow. Until the staged plan arrives, the page is its
 * heading alone.
 */
@ClientSide
public final class TomorrowAgendaPageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final int LIST_HEIGHT = PageColumn.BOTTOM - DayAgendaRowNodes.HEADING_BOTTOM;

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return Set.of(VillagerBookFacts.Group.TOMORROW_PLAN);
    }

    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        VillagerDayPlanSnapshot tomorrowPlan = facts.tomorrowPlan();
        if (tomorrowPlan == null || tomorrowPlan.plan() == null) {
            return new PageRuledHeadingNode(DayAgendaText.headingText(null));
        }

        // A new staged day starts at the top again, and a resend of the same day keeps the reader's place
        DayAgenda agenda = DayAgendaAssembly.forTomorrow(tomorrowPlan.plan());
        return PageStackNode.startingWith(new PageRuledHeadingNode(DayAgendaText.headingText(tomorrowPlan.plan())))
                .thenAfterGap(0, DayAgendaRowNodes.listOf(agenda, LIST_HEIGHT, tomorrowPlan.plan().calendarDay()))
                .build();
    }

}
