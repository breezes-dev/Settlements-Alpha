package dev.breezes.settlements.presentation.ui.book.pets;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPet;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageGrounds;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import org.joml.Quaternionf;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A pet drawn standing still in a square of a page. It draws a stand-in, a client-only entity of the pet's kind that is
 * never added to a level and never ticks. The stand-in holds the level it was made in, so let go of the portrait when
 * that level unloads.
 */
@ClientSide
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class PetPortrait {

    /**
     * The portrait's width and height in page px.
     */
    public static final int SIZE = 24;

    /**
     * Turns the pet's face to the viewer's left by 35 degrees and tips its back toward them by 18. The half turn about
     * z stands it up, since a page's y runs down.
     */
    private static final Quaternionf VIEW = new Quaternionf()
            .rotateZ((float) Math.PI)
            .rotateX((float) Math.toRadians(-18.0D))
            .rotateY((float) Math.toRadians(180.0D - 35.0D));

    /**
     * The well's own color at 61% opacity.
     */
    private static final int SILHOUETTE_WASH = 0x9C000000 | (PageGrounds.PAGE_PAPER_HIGH & 0x00FFFFFF);

    private final TamableAnimal standIn;
    private final PetPortraitFraming framing;

    /**
     * Makes the portrait of a listed pet in the client's current level, or returns null for a kind that has no
     * portrait. A pet with no display tag looks like a new pet of its kind.
     */
    @Nullable
    public static PetPortrait createFor(@Nonnull VillagerListedPet pet) {
        EntityType<?> kind = BuiltInRegistries.ENTITY_TYPE.getOptional(pet.petTypeId()).orElse(null);
        if (kind == null) {
            return null;
        }
        if (!(kind.create(Minecraft.getInstance().level) instanceof TamableAnimal standIn)
                || !(standIn instanceof VillagerPet standInPet)) {
            return null;
        }

        // The game numbers entities from 1, so nothing that looks an entity up by its id takes this for a real one
        standIn.setId(-1);
        // A living entity is made with its head turned a few random degrees
        standIn.setYHeadRot(0.0F);
        // Without the side effects, which would replace a wolf's maximum health
        standIn.setTame(true, false);
        if (pet.state() != null && pet.state().displayTag() != null) {
            standInPet.loadDisplayTag(pet.state().displayTag());
        }

        PetPortraitFraming framing = PetPortraitFraming.of(standIn);
        if (framing == null) {
            return null;
        }
        return new PetPortrait(standIn, framing);
    }

    /**
     * Draws the pet over whatever is in the square, clipped to it.
     *
     * @param left        the page x of the square's left edge
     * @param top         the page y of the square's top edge
     * @param healthShare the pet's health as a share of its maximum, from 0 to 1
     */
    public void draw(@Nonnull PageCanvas canvas, int left, int top, float healthShare) {
        this.standIn.setHealth(healthShare * this.standIn.getMaxHealth());
        canvas.renderEntity(this.standIn, left, top, SIZE, this.framing.getFeetX(), this.framing.getFeetY(),
                this.framing.getPixelsPerBlock(), VIEW);
    }

    /**
     * Draws the shape of a pet in full health, in black under a wash of the well's color that covers the whole square.
     *
     * @param left the page x of the square's left edge
     * @param top  the page y of the square's top edge
     */
    public void drawSilhouette(@Nonnull PageCanvas canvas, int left, int top) {
        // Drawing already batched would turn black too
        canvas.flush();
        RenderSystem.setShaderColor(0.0F, 0.0F, 0.0F, 1.0F);
        try {
            this.draw(canvas, left, top, 1.0F);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
        // The pet has written depth above the page's plane, so the wash must not test it
        canvas.fill(RenderType.guiOverlay(), left, top, left + SIZE, top + SIZE, SILHOUETTE_WASH);
    }

}
