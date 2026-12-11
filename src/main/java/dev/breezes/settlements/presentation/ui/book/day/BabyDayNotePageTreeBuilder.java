package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageParagraph;
import dev.breezes.settlements.presentation.ui.pages.PageTextBlockNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Set;

/**
 * Builds the two-paragraph note for a baby's Day spread, centered vertically in the content column with each line
 * that fits centered horizontally. The note reads none of the villager's facts.
 */
@ClientSide
public final class BabyDayNotePageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.baby_day.";
    private static final int NOTE_DECLARED_LINES = 6;

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return Set.of();
    }

    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        return PageTextBlockNode.builder()
                .paragraphs(List.of(paragraph("note", PageInks.PRIMARY), paragraph("aside", PageInks.SECONDARY)))
                .declaredLines(NOTE_DECLARED_LINES)
                .centeredOnLines(true)
                .regionHeightToCenterIn(PageColumn.BOTTOM - PageColumn.TOP)
                .build();
    }

    private static PageParagraph paragraph(@Nonnull String keySuffix, int ink) {
        return new PageParagraph(Component.translatable(KEY_PREFIX + keySuffix).getString(), ink);
    }

}
