package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.application.ui.book.pets.VillagerListedPetState;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.infrastructure.minecraft.text.TranslatableNameComponents;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.book.VillagerFindablePets;
import dev.breezes.settlements.presentation.ui.pages.PageClick;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlot;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlotNode;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageLineIcon;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageNoteRowNode;
import dev.breezes.settlements.presentation.ui.pages.PageParagraph;
import dev.breezes.settlements.presentation.ui.pages.PageRowListNode;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.presentation.ui.pages.PageTextBlockNode;
import dev.breezes.settlements.presentation.ui.pages.PageWellRowNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Builder for the Pets page: the villager's pets in the order they were bonded, or the picture that faces the note of
 * a villager who keeps none and has no room for any, a baby included.
 */
@ClientSide
public final class PetsPageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.pets.";
    private static final Set<VillagerBookFacts.Group> GROUPS_READ =
            Set.of(VillagerBookFacts.Group.PETS, VillagerBookFacts.Group.FINDABLE_PETS);
    private static final ResourceLocation ALCHEMICAL_SLIME_ID = ResourceLocationUtil.mod("alchemical_slime");

    private final boolean baby;
    private final PetPortraits<PetPortrait> portraits;
    private final Predicate<UUID> findPet;

    /**
     * @param baby      whether the page belongs to a baby
     * @param portraits the portraits every built page draws from, so a rebuilt page shows the ones already made
     * @param findPet   points the reader to the pet with the entity UUID, and answers whether it could
     */
    public PetsPageTreeBuilder(boolean baby,
                               @Nonnull PetPortraits<PetPortrait> portraits,
                               @Nonnull Predicate<UUID> findPet) {
        this.baby = baby;
        this.portraits = portraits;
        this.findPet = findPet;
    }

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return GROUPS_READ;
    }

    /**
     * Builds the page. While the pets are missing, an adult's page holds its heading alone. While which pets can be found
     * is missing, every pet is too far away.
     */
    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        VillagerPetsSnapshot snapshot = facts.pets();
        if (showsPictureAndNote(this.baby, snapshot)) {
            return new PageDecorationSlotNode(PageDecorationSlot.PETS_PICTURE,
                    PageDecorationSlot.PETS_PICTURE.spriteOf("cat_stroll"));
        }

        PageRuledHeadingNode heading = new PageRuledHeadingNode(Component.translatable(KEY_PREFIX + "heading"));
        if (snapshot == null) {
            return heading;
        }
        PageStackNode.Builder page = PageStackNode.startingWith(heading);
        if (snapshot.pets().isEmpty()) {
            return page.thenAfterGap(2, noteBelowHeading(KEY_PREFIX + "none_yet")).build();
        }

        VillagerFindablePets findablePets = facts.findablePets();
        PageRowListNode.Builder list = PageRowListNode.inViewportDownTo(PageColumn.BOTTOM, "pets.list");
        for (VillagerListedPet pet : snapshot.pets()) {
            boolean findable = findablePets != null && findablePets.petIds().contains(pet.petId());
            list.row(pet.petId(), this.createPetRow(pet, findable));
        }
        if (snapshot.petsLeftOut() > 0) {
            list.row("pets.more", new PageNoteRowNode(Component.translatable(KEY_PREFIX + "more",
                    PetNumberText.compactCount(snapshot.petsLeftOut()))));
        }
        return page.thenAfterGap(2, list.build()).build();
    }

    /**
     * Whether the spread is the picture facing a note: always for a baby, and for an adult once the facts show neither
     * a pet nor room for one.
     *
     * @param snapshot the villager's pets, or null while they are missing
     */
    static boolean showsPictureAndNote(boolean baby, @Nullable VillagerPetsSnapshot snapshot) {
        return baby || (snapshot != null && snapshot.pets().isEmpty() && snapshot.countLimits().isEmpty());
    }

    /**
     * A short stated absence under a page's heading.
     */
    static PageNode noteBelowHeading(@Nonnull String key) {
        return PageTextBlockNode.builder()
                .paragraphs(List.of(new PageParagraph(Component.translatable(key).getString(), PageInks.SECONDARY)))
                .declaredLines(2)
                .build();
    }

    static Component petKindName(@Nonnull ResourceLocation petTypeId) {
        return Component.translatable(Util.makeDescriptionId("entity", petTypeId));
    }

    /**
     * What a click on a pet's row does: it points the reader to a pet that the row says can be found, and is refused
     * when that pet has left since. On any other row it is refused.
     */
    PageClick createFindClick(@Nonnull UUID petId, boolean findable) {
        if (!findable) {
            // Not looked up, so a click never does what the row says it can't
            return () -> PageClick.Outcome.REFUSED;
        }
        return () -> this.findPet.test(petId) ? PageClick.Outcome.CLOSE_BOOK : PageClick.Outcome.REFUSED;
    }

    private PageNode createPetRow(VillagerListedPet pet, boolean findable) {
        VillagerListedPetState state = pet.state();
        TranslatableName customName = state == null ? null : state.customName();
        Component kindName = petKindName(pet.petTypeId());
        Component label = kindName;
        if (customName != null) {
            label = TranslatableNameComponents.componentOf(customName);
        } else if (pet.petTypeId().equals(ALCHEMICAL_SLIME_ID)) {
            // The kind's full name is too wide to share its line with the health
            label = Component.translatable(KEY_PREFIX + "short_kind.alchemical_slime");
        }

        List<Component> narration = new ArrayList<>();
        if (customName != null) {
            narration.add(label);
        }
        narration.add(kindName);

        PageWellRowNode.PageWellRowNodeBuilder row = PageWellRowNode.builder()
                .wellContent(new PetPortraitNode(pet, this.portraits,
                        PageColumn.LEFT + (PageWellRowNode.WELL_SIZE - PetPortrait.SIZE) / 2))
                .label(PageWellRowNode.Line.builder()
                        .text(label)
                        .ink(customName == null ? PageInks.SECONDARY : PageInks.PRIMARY)
                        .build());

        if (state != null) {
            // The casts saturate, so a health past the integer types prints as the largest count
            long health = (long) Math.ceil(state.health());
            long maxHealth = (long) Math.ceil(state.maxHealth());
            String printedHealth = PetNumberText.compactCount(health);
            String printedMaxHealth = PetNumberText.compactCount(maxHealth);
            row.value(PageWellRowNode.Line.builder()
                    .text(Component.translatable(KEY_PREFIX + "fraction", printedHealth, printedMaxHealth))
                    .ink(health < maxHealth ? PageInks.PRIMARY : PageInks.SECONDARY)
                    .icon(PageLineIcon.HEART)
                    .build());
            narration.add(Component.translatable("ui.settlements.book.health", printedHealth, printedMaxHealth));
        }

        BlockPos position = state == null ? null : state.position();
        PageWellRowNode.Line.LineBuilder place = PageWellRowNode.Line.builder()
                .ink(PageInks.SECONDARY)
                .icon(PageLineIcon.PIN);
        if (position == null) {
            MutableComponent farOff = Component.translatable(KEY_PREFIX + "far_off");
            place.text(farOff);
            narration.add(farOff);
        } else {
            String coordinates = position.toShortString();
            place.text(Component.literal(coordinates));
            narration.add(Component.translatable(KEY_PREFIX + "place", coordinates));
        }

        Component clickHint = Component.translatable(KEY_PREFIX + (findable ? "click_to_find" : "too_far_to_find"));
        narration.add(clickHint);

        return row.detail(place.build())
                .narration(CommonComponents.joinForNarration(narration.toArray(new Component[0])))
                .clickHint(clickHint)
                .click(this.createFindClick(pet.petId(), findable))
                .build();
    }

}
