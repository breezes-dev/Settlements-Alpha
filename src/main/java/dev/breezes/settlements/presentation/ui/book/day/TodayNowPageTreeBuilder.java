package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageActionHeaderNode;
import dev.breezes.settlements.presentation.ui.pages.PageBannerNode;
import dev.breezes.settlements.presentation.ui.pages.PageClampedTextNode;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageIconStripNode;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageNoteRowNode;
import dev.breezes.settlements.presentation.ui.pages.PageRowListNode;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.presentation.ui.pages.PageTableRowNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * Builds Today's left page, Now: the heading "Today" over what the villager is doing, whom and why, its spare time,
 * and the chances it is open to. Each part takes the room the parts above it leave, and the chance list takes what is
 * left down to the column's foot.
 */
@ClientSide
public final class TodayNowPageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final int GAP_AFTER_HEADING = 3;
    private static final int GAP_AFTER_HEADER = 5;
    private static final int GAP_AFTER_RECIPIENT = 4;
    private static final int GAP_AFTER_REASON = 5;
    private static final int GAP_AFTER_SPARE_TIME = 5;
    private static final int GAP_ABOVE_BANNER = 2;
    private static final int RECIPIENT_LINES = 2;
    private static final int REASON_LINES = 6;
    private static final int PARAGRAPH_ROOM = PageColumn.ROW_CONTENT_RIGHT - PageColumn.TEXT_LEFT;

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return Set.of(VillagerBookFacts.Group.TODAY_PLAN, VillagerBookFacts.Group.DAY_PROGRESS,
                VillagerBookFacts.Group.SYNCED_FACTS);
    }

    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        DayNow now = DayNowAssembly.forToday(facts.todayPlan(), facts.dayProgress());

        PageStackNode.Builder page = PageStackNode.startingWith(
                new PageRuledHeadingNode(Component.translatable("ui.settlements.book.spread.today")));
        int gapAbove = GAP_AFTER_HEADING;

        String recipientName = DayDisplayLookups.recipientNameOf(now.recipient());
        Component recipientText = recipientName == null ? null : DayNowText.recipientText(recipientName);
        if (now.header() != null) {
            page.thenAfterGap(gapAbove, headerNodeOf(now.header(), recipientText, now.reason(), facts));
            gapAbove = GAP_AFTER_HEADER;
        }
        if (recipientText != null) {
            page.thenAfterGap(gapAbove, paragraphOf(recipientText, PageInks.PRIMARY, RECIPIENT_LINES));
            gapAbove = GAP_AFTER_RECIPIENT;
        }
        if (!now.reason().isEmpty()) {
            page.thenAfterGap(gapAbove, paragraphOf(Component.literal(now.reason()), PageInks.REASON, REASON_LINES));
            gapAbove = GAP_AFTER_REASON;
        }
        if (now.spareTime() != null) {
            page.thenAfterGap(gapAbove, spareTimeStripOf(now.spareTime()));
            gapAbove = GAP_AFTER_SPARE_TIME;
        }
        if (now.chances() != null) {
            page.thenAfterGap(gapAbove + GAP_ABOVE_BANNER, new PageBannerNode(DayNowText.chanceHeading()));
            switch (now.chances()) {
                case DayNow.ChanceSection.Pending ignored -> {
                }
                case DayNow.ChanceSection.Note note ->
                        page.thenAfterGap(0, new PageNoteRowNode(DayNowText.chanceNoteText(note.kind())));
                case DayNow.ChanceSection.Open open ->
                        page.thenAfterGap(0, chanceListOf(open, scrollIdentityOf(facts)));
            }
        }
        return page.build();
    }

    /**
     * The identity of the chance list's scroll: the plan's serial, so a resend of the same plan keeps the reader's
     * place and a new plan starts at the top.
     *
     * @param facts facts holding a snapshot for today
     */
    static Object scrollIdentityOf(VillagerBookFacts facts) {
        return facts.todayPlan().planSerial();
    }

    private static PageNode headerNodeOf(DayNow.Header header, @Nullable Component recipientText,
                                         String reason,
                                         VillagerBookFacts facts) {
        ItemStack icon = switch (header.action()) {
            case DayNow.Action.Running running -> DayDisplayLookups.iconOf(running.display());
            case DayNow.Action.Idle idle -> DayDisplayLookups.iconOf(idle.activity(), facts.syncedFacts());
        };
        return PageActionHeaderNode.builder()
                .icon(icon)
                .firstLine(DayNowText.actionText(header.action()))
                .secondLine(DayNowText.statusText(header.status()))
                .narration(DayNowText.narrationOf(header, recipientText, reason))
                .build();
    }

    private static PageNode paragraphOf(Component text, int ink, int declaredLines) {
        return PageClampedTextNode.builder()
                .text(text)
                .ink(ink)
                .left(PageColumn.TEXT_LEFT)
                .wrapWidth(PARAGRAPH_ROOM)
                .declaredLines(declaredLines)
                .build();
    }

    private static PageNode spareTimeStripOf(DayNow.SpareTime spareTime) {
        List<PageIconStripNode.Entry> entries = spareTime.behaviorsToShow().stream()
                .map(display -> new PageIconStripNode.Entry(DayDisplayLookups.iconOf(display),
                        Component.translatable(display.displayNameKey())))
                .toList();
        return PageIconStripNode.builder()
                .label(DayNowText.spareTimeLabel())
                .labelSentence(DayNowText.spareTimeSentence(spareTime))
                .entries(entries)
                .build();
    }

    /**
     * A list of the open chances that reaches down to the column's foot, whatever room the parts above it left.
     */
    private static PageNode chanceListOf(DayNow.ChanceSection.Open open, Object scrollIdentity) {
        PageRowListNode.Builder list = PageRowListNode.inViewportDownTo(PageColumn.BOTTOM, scrollIdentity)
                .peeking();
        for (DayNow.OpenChance chance : open.chances()) {
            PageTableRowNode.PageTableRowNodeBuilder row = PageTableRowNode.builder()
                    .icon(DayDisplayLookups.iconOf(chance.display()))
                    .name(Component.translatable(chance.display().displayNameKey()))
                    .nameInk(PageInks.PRIMARY);
            if (!chance.reason().isEmpty()) {
                row.clampedSecondText(Component.literal(chance.reason())).secondTextInk(PageInks.REASON);
            }
            list.row(chance.planIndex(), row.build());
        }
        return list.build();
    }

}
