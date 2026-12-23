package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageGrounds;
import dev.breezes.settlements.presentation.ui.pages.PageItemIconNode;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import java.util.Map;

/**
 * A listed pet in its well: its portrait, or its silhouette while its state is unknown. A pet without a portrait shows
 * the item its kind goes by. It has no hit target or narration.
 * <p>
 * The first drawing makes the portrait, which allocates.
 */
@ClientSide
final class PetPortraitNode extends PageNode {

    private final VillagerListedPet pet;
    private final PetPortraits<PetPortrait> portraits;
    private final PageItemIconNode kindIcon;

    PetPortraitNode(@Nonnull VillagerListedPet pet, @Nonnull PetPortraits<PetPortrait> portraits, int left) {
        super(left, PetPortrait.SIZE);
        this.pet = pet;
        this.portraits = portraits;

        Map<ResourceLocation, Item> itemsByKind = Map.of(
                ResourceLocationUtil.mod("settlements_wolf"), Items.BONE,
                ResourceLocationUtil.mod("settlements_cat"), Items.COD,
                ResourceLocationUtil.mod("alchemical_slime"), Items.SLIME_BALL,
                ResourceLocationUtil.mod("tuffie"), Items.CHISELED_TUFF_BRICKS);
        Item item = itemsByKind.getOrDefault(pet.petTypeId(), Items.NAME_TAG);
        this.kindIcon = new PageItemIconNode(new ItemStack(item),
                left + (PetPortrait.SIZE - PageItemIconNode.SIZE) / 2);
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.kindIcon.layOut(font, top + (PetPortrait.SIZE - PageItemIconNode.SIZE) / 2);
        return PetPortrait.SIZE;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        PetPortrait portrait = this.portraits.portraitOf(this.pet);
        if (portrait == null) {
            this.kindIcon.draw(canvas, font);
            return;
        }

        int left = this.getLeft();
        int top = this.getTop();
        try {
            if (this.pet.state() == null) {
                portrait.drawSilhouette(canvas, left, top);
            } else {
                portrait.draw(canvas, left, top, this.pet.state().healthShare());
            }
        } catch (RuntimeException exception) {
            this.portraits.giveUpOn(this.pet, exception);
            // Part of the pet may be drawn, and its depth stands above the page's plane
            canvas.fill(RenderType.guiOverlay(), left, top, left + PetPortrait.SIZE, top + PetPortrait.SIZE,
                    PageGrounds.PAGE_PAPER_HIGH);
            this.kindIcon.draw(canvas, font);
        }
    }

}
