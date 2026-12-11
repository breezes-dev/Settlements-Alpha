package dev.breezes.settlements.presentation.ui.book.character;

import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.presentation.ui.book.BookDecorationTable;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.book.VillagerSyncedFacts;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlot;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlotNode;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageLayersNode;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageParagraph;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.presentation.ui.pages.PageTextBlockNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Builds the "Around the village" page with a character sketch area and a footer slot reserved in every state.
 */
@ClientSide
public final class AroundTheVillagePageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.";
    private static final int SKETCH_DECLARED_LINES = 15;
    private static final Set<VillagerBookFacts.Group> GROUPS_READ =
            Set.of(VillagerBookFacts.Group.NATURE, VillagerBookFacts.Group.SYNCED_FACTS);

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return GROUPS_READ;
    }

    /**
     * Builds the page with the character sketch when written, or a line in secondary ink explaining why it is absent.
     * Leaves the sketch area blank when nature facts are missing.
     */
    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        PageNode flowingContent = PageStackNode.startingWith(new PageRuledHeadingNode(text("sketch.heading")))
                .thenAfterGap(2, PageTextBlockNode.builder()
                        .paragraphs(sketchParagraphs(facts.nature()))
                        .declaredLines(SKETCH_DECLARED_LINES)
                        .build())
                .build();

        // The slot shows its placeholder wherever no drawing is known
        ResourceLocation footerSprite = null;
        VillagerSyncedFacts syncedFacts = facts.syncedFacts();
        if (syncedFacts != null) {
            footerSprite = BookDecorationTable.spriteOf(syncedFacts, PageDecorationSlot.FOOTER_MEDIUM).orElse(null);
        }

        return PageLayersNode.layers()
                .atContainerTop(flowingContent)
                .atPageTop(PageDecorationSlot.FOOTER_MEDIUM.getTop(),
                        new PageDecorationSlotNode(PageDecorationSlot.FOOTER_MEDIUM, footerSprite))
                .build();
    }

    private static List<PageParagraph> sketchParagraphs(@Nullable VillagerNatureSnapshot nature) {
        if (nature == null) {
            return List.of();
        }

        return switch (nature.personaState()) {
            case WRITTEN -> List.of(new PageParagraph(
                    Objects.requireNonNull(nature.characterSketch(), "A written persona has its sketch"),
                    PageInks.PRIMARY));
            case FORMING -> List.of(new PageParagraph(text("sketch.forming").getString(), PageInks.SECONDARY));
            case OFF -> List.of(new PageParagraph(text("sketch.off").getString(), PageInks.SECONDARY));
        };
    }

    private static Component text(@Nonnull String keySuffix) {
        return Component.translatable(KEY_PREFIX + keySuffix);
    }

}
