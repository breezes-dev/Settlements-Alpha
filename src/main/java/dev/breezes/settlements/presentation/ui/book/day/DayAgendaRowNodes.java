package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.presentation.ui.pages.PageCenteredRuleNode;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageNoteRowNode;
import dev.breezes.settlements.presentation.ui.pages.PageRowListNode;
import dev.breezes.settlements.presentation.ui.pages.PageTableRowNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;

/**
 * Turns a Day agenda into the row list that draws it.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DayAgendaRowNodes {

    /**
     * The page y just below a page's ruled heading.
     */
    static final int HEADING_BOTTOM = 17;

    /**
     * Builds the row list for an agenda.
     *
     * @param viewportHeight the list's height in page pixels
     * @param scrollIdentity a value-equal object: a rebuilt list with an equal one keeps the reader's place, and a
     *                       list with another one starts at the agenda's initial row
     */
    static PageRowListNode listOf(@Nonnull DayAgenda agenda, int viewportHeight, @Nonnull Object scrollIdentity) {
        PageRowListNode.Builder list = PageRowListNode.inViewport(viewportHeight, scrollIdentity)
                .startingAtRow(agenda.initialFirstRow());
        for (DayAgendaRow row : agenda.rows()) {
            list.row(row.key(), nodeOf(row));
        }
        return list.build();
    }

    private static PageNode nodeOf(DayAgendaRow row) {
        return switch (row) {
            case DayAgendaRow.PlanRow planRow -> planRowNode(planRow);
            case DayAgendaRow.RunRow runRow -> runRowNode(runRow);
            case DayAgendaRow.Rule rule -> new PageCenteredRuleNode(rule.glyph(), DayAgendaText.ruleLabel(rule));
            case DayAgendaRow.Note note -> new PageNoteRowNode(DayAgendaText.noteText(note));
        };
    }

    private static PageNode planRowNode(DayAgendaRow.PlanRow row) {
        PageTableRowNode.PageTableRowNodeBuilder builder = tableRow(row.display(), row.settled())
                .time(Component.literal(DayAgendaText.clockText(row.plannedFor())))
                .mark(row.mark())
                .statusHoverText(DayAgendaText.planRowHoverText(row));
        if (!row.reason().isEmpty()) {
            builder.clampedSecondText(Component.literal(row.reason())).secondTextInk(PageInks.REASON);
        }
        return builder.build();
    }

    private static PageNode runRowNode(DayAgendaRow.RunRow row) {
        PageTableRowNode.PageTableRowNodeBuilder builder = tableRow(row.display(), row.settled())
                .time(Component.literal(DayAgendaText.clockText(row.time())))
                .mark(row.mark())
                .statusHoverText(DayAgendaText.runRowHoverText(row));
        switch (row.secondText()) {
            case DayAgendaRunSecondText.ReplacedPlanReason replaced ->
                    builder.clampedSecondText(Component.literal(replaced.reason())).secondTextInk(PageInks.REASON);
            case DayAgendaRunSecondText.HowItCameAbout howItCameAbout -> {
                String recipientName = DayDisplayLookups.recipientNameOf(howItCameAbout.recipient());
                builder.secondTextInk(PageInks.SECONDARY);
                if (recipientName == null) {
                    builder.clampedSecondText(DayAgendaText.originText(howItCameAbout.origin()));
                } else {
                    builder.nameInSecondText(recipientName)
                            .secondTextAroundName(name ->
                                    DayAgendaText.originWithRecipientText(howItCameAbout.origin(), name));
                }
            }
        }
        return builder.build();
    }

    /**
     * A bold name over a behavior's icon, primary until the row settles and secondary after.
     */
    private static PageTableRowNode.PageTableRowNodeBuilder tableRow(BehaviorDisplayMetadata display, boolean settled) {
        return PageTableRowNode.builder()
                .icon(DayDisplayLookups.iconOf(display))
                .name(Component.translatable(display.displayNameKey()))
                .bold(true)
                .nameInk(settled ? PageInks.SECONDARY : PageInks.PRIMARY);
    }

}
