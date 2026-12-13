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
import javax.annotation.Nullable;
import java.util.Set;

/**
 * Builds Today's right page: the ruled heading, naming the plan day's type, over the agenda of today's plan, its
 * progress, and the record. The agenda stops above the page's turn row. Until today's plan arrives, the page is its
 * heading alone.
 */
@ClientSide
public final class TodayAgendaPageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final int LIST_HEIGHT = PageColumn.BOTTOM_ABOVE_TURN_ROW - DayAgendaRowNodes.HEADING_BOTTOM;

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return Set.of(VillagerBookFacts.Group.TODAY_PLAN, VillagerBookFacts.Group.DAY_PROGRESS,
                VillagerBookFacts.Group.DAY_RECORD);
    }

    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        VillagerDayPlanSnapshot todayPlan = facts.todayPlan();
        if (todayPlan == null) {
            return new PageRuledHeadingNode(DayAgendaText.headingText(null));
        }

        PageNode heading = new PageRuledHeadingNode(DayAgendaText.headingText(todayPlan.plan()));
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan, facts.dayProgress(), facts.dayRecord());
        return PageStackNode.startingWith(heading)
                .thenAfterGap(0, DayAgendaRowNodes.listOf(agenda, LIST_HEIGHT, scrollIdentityOf(facts)))
                .build();
    }

    /**
     * The identity of the agenda's scroll. With a plan, the plan's serial and whether its progress is held, so
     * progress arriving after its plan takes the initial scroll and a resend of any group keeps the reader's place.
     * With no plan, the record's day, so a new day's record takes the initial scroll.
     *
     * @param facts facts holding a snapshot for today
     */
    static Object scrollIdentityOf(VillagerBookFacts facts) {
        VillagerDayPlanSnapshot todayPlan = facts.todayPlan();
        if (todayPlan.plan() != null) {
            return new TodayScrollIdentity(todayPlan.planSerial(), facts.dayProgress() != null, null);
        }
        return new TodayScrollIdentity(0, false,
                facts.dayRecord() == null ? null : facts.dayRecord().calendarDay());
    }

    /**
     * The value the agenda's row list keeps its place by across rebuilds.
     *
     * @param planSerial        today's plan serial, zero when there is no plan
     * @param progressHeld      whether the progress for the plan is held, always false when there is no plan
     * @param recordCalendarDay the held record's calendar day when there is no plan, otherwise null
     */
    private record TodayScrollIdentity(int planSerial, boolean progressHeld, @Nullable Long recordCalendarDay) {

    }

}
