package dev.breezes.settlements.presentation.ui.book.character;

import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageBannerNode;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageParagraph;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.presentation.ui.pages.PageTextBlockNode;
import dev.breezes.settlements.presentation.ui.pages.PageTraitRowNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * Builds the Nature page with six inborn traits in two groups covering the body, mind, and temperament. Its content
 * fills the column to the bottom when the intro wraps to its two declared lines.
 */
@ClientSide
public final class NaturePageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.";
    private static final int INTRO_DECLARED_LINES = 2;
    private static final Set<VillagerBookFacts.Group> GROUPS_READ = Set.of(VillagerBookFacts.Group.NATURE);

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return GROUPS_READ;
    }

    /**
     * Builds the page with grade pips when nature facts are present. When those facts are missing, the trait rows
     * keep their wells, icons, names, and positions.
     */
    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        VillagerNatureSnapshot nature = facts.nature();
        PageNode intro = PageTextBlockNode.builder()
                .paragraphs(List.of(new PageParagraph(text("nature.intro").getString(), PageInks.SECONDARY)))
                .declaredLines(INTRO_DECLARED_LINES)
                .build();
        return PageStackNode.startingWith(new PageRuledHeadingNode(text("nature.heading")))
                .thenAfterGap(2, intro)
                .thenAfterGap(6, new PageBannerNode(text("nature.body")))
                .thenAfterGap(1, traitRow(GeneType.STRENGTH, nature))
                .thenAfterGap(2, traitRow(GeneType.CONSTITUTION, nature))
                .thenAfterGap(2, traitRow(GeneType.AGILITY, nature))
                .thenAfterGap(6, new PageBannerNode(text("nature.mind")))
                .thenAfterGap(1, traitRow(GeneType.INTELLIGENCE, nature))
                .thenAfterGap(2, traitRow(GeneType.WILL, nature))
                .thenAfterGap(2, traitRow(GeneType.CHARISMA, nature))
                .build();
    }

    private static PageNode traitRow(@Nonnull GeneType gene, @Nullable VillagerNatureSnapshot nature) {
        ItemStack icon = new ItemStack(iconOf(gene));
        Component name = text(nameKeySuffix(gene));
        if (nature == null) {
            return PageTraitRowNode.withGradeNotYetKnown(icon, name);
        }
        return new PageTraitRowNode(icon, name, filledPipsOf(nature.geneValues().get(gene.ordinal())));
    }

    /**
     * The number of filled pips from one to five. Each of 0.2, 0.4, 0.6, and 0.8 is the inclusive start of the next
     * grade.
     */
    private static int filledPipsOf(double geneValue) {
        // Compared against the cuts, since dividing by 0.2 leaves 0.6 just short of 3 steps
        if (geneValue >= 0.8) {
            return 5;
        }
        if (geneValue >= 0.6) {
            return 4;
        }
        if (geneValue >= 0.4) {
            return 3;
        }
        if (geneValue >= 0.2) {
            return 2;
        }
        return 1;
    }

    private static Item iconOf(@Nonnull GeneType gene) {
        return switch (gene) {
            case STRENGTH -> Items.IRON_INGOT;
            case CONSTITUTION -> Items.GOLDEN_APPLE;
            case AGILITY -> Items.LEATHER_BOOTS;
            case INTELLIGENCE -> Items.BOOK;
            case WILL -> Items.SHIELD;
            case CHARISMA -> Items.POPPY;
        };
    }

    private static String nameKeySuffix(@Nonnull GeneType gene) {
        return switch (gene) {
            case STRENGTH -> "gene.strength";
            case CONSTITUTION -> "gene.constitution";
            case AGILITY -> "gene.agility";
            case INTELLIGENCE -> "gene.intelligence";
            case WILL -> "gene.will";
            case CHARISMA -> "gene.charisma";
        };
    }

    private static Component text(@Nonnull String keySuffix) {
        return Component.translatable(KEY_PREFIX + keySuffix);
    }

}
