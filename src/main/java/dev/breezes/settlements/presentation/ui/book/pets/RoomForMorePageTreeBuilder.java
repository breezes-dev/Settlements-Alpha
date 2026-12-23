package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.application.ui.book.pets.VillagerPetCountLimitEntry;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.domain.animal.PetCountLimit;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageItemIconNode;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageParagraph;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.presentation.ui.pages.PageTextBlockNode;
import dev.breezes.settlements.presentation.ui.pages.PageWellRowNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Builder for the page facing the pets: how many the villager keeps and may keep of each kind its trade takes in, or the
 * note of a villager who keeps none and has no room for any, a baby included.
 */
@ClientSide
public final class RoomForMorePageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.pets.";
    private static final Set<VillagerBookFacts.Group> GROUPS_READ = Set.of(VillagerBookFacts.Group.PETS);

    private final Component villagerName;
    private final boolean baby;

    public RoomForMorePageTreeBuilder(@Nonnull Component villagerName, boolean baby) {
        this.villagerName = villagerName;
        this.baby = baby;
    }

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return GROUPS_READ;
    }

    /**
     * Builds the page. While the pets are missing, an adult's page holds its heading alone.
     */
    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        VillagerPetsSnapshot snapshot = facts.pets();
        if (PetsPageTreeBuilder.showsPictureAndNote(this.baby, snapshot)) {
            return this.createNote();
        }

        PageRuledHeadingNode heading =
                new PageRuledHeadingNode(Component.translatable(KEY_PREFIX + "room.heading"));
        if (snapshot == null) {
            return heading;
        }
        PageStackNode.Builder page = PageStackNode.startingWith(heading);
        if (snapshot.countLimits().isEmpty()) {
            return page.thenAfterGap(2,
                    PetsPageTreeBuilder.noteBelowHeading(KEY_PREFIX + "room.trade_takes_none")).build();
        }

        int gapAbove = 2;
        for (VillagerPetCountLimitEntry entry : snapshot.countLimits()) {
            page.thenAfterGap(gapAbove, createCountLimitRow(entry));
            gapAbove = 0;
        }
        return page.build();
    }

    private PageNode createNote() {
        String noteKey = KEY_PREFIX + (this.baby ? "baby" : "none");
        return PageTextBlockNode.builder()
                .paragraphs(List.of(
                        new PageParagraph(Component.translatable(noteKey + ".note", this.villagerName).getString(),
                                PageInks.PRIMARY),
                        new PageParagraph(Component.translatable(noteKey + ".aside").getString(), PageInks.SECONDARY)))
                .declaredLines(6)
                .centeredOnLines(true)
                .regionHeightToCenterIn(PageColumn.BOTTOM - PageColumn.TOP)
                .build();
    }

    private static PageNode createCountLimitRow(VillagerPetCountLimitEntry entry) {
        PetCountLimit countLimit = entry.countLimit();
        boolean locked = countLimit.limit() <= 0;
        Component kindName = PetsPageTreeBuilder.petKindName(entry.petTypeId());
        Component count = Component.translatable(KEY_PREFIX + "fraction",
                PetNumberText.compactCount(countLimit.keptCount()), PetNumberText.compactCount(countLimit.limit()));
        Item icon = BuiltInRegistries.ITEM.getOptional(entry.iconItemId()).orElse(Items.PAPER);

        List<Component> narration = new ArrayList<>(List.of(kindName, count));
        PageWellRowNode.PageWellRowNodeBuilder row = PageWellRowNode.builder()
                .wellContent(new PageItemIconNode(new ItemStack(icon),
                        PageColumn.LEFT + (PageWellRowNode.WELL_SIZE - PageItemIconNode.SIZE) / 2))
                .ghosted(locked)
                .label(PageWellRowNode.Line.builder()
                        .text(kindName)
                        .ink(locked ? PageInks.SECONDARY : PageInks.PRIMARY)
                        .build())
                .value(PageWellRowNode.Line.builder()
                        .text(count)
                        .ink(countLimit.keptCount() < countLimit.limit() ? PageInks.PRIMARY : PageInks.SECONDARY)
                        .build());

        if (countLimit.nextRaiseExpertise() != null) {
            Component raise = Component.translatable(KEY_PREFIX + "room.at_level",
                    PetNumberText.compactCount(countLimit.addedAtNextRaise()),
                    Component.translatable("merchant.level." + countLimit.nextRaiseExpertise().getLevel()));
            row.detail(PageWellRowNode.Line.builder().text(raise).ink(PageInks.SECONDARY).build());
            narration.add(raise);
        }

        return row.narration(CommonComponents.joinForNarration(narration.toArray(new Component[0]))).build();
    }

}
