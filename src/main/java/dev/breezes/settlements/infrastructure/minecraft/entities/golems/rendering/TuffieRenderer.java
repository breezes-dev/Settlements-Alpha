package dev.breezes.settlements.infrastructure.minecraft.entities.golems.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Renders a {@link Tuffie} with {@link TuffieModel} at 0.6 of the model's Blockbench size.
 */
@ClientSide
public class TuffieRenderer extends MobRenderer<Tuffie, TuffieModel> {

    private static final ResourceLocation TEXTURE = ResourceLocationUtil.mod("textures/entity/tuffie.png");
    private static final float MODEL_SCALE = 0.6F;

    public TuffieRenderer(@Nonnull EntityRendererProvider.Context context) {
        super(context, new TuffieModel(context.bakeLayer(TuffieModel.LAYER)), 0.4F);
        this.addLayer(new TuffieHotRockLayer(this));
        this.addLayer(new TuffieCracksLayer(this));
        this.addLayer(new TuffieHeatGlowLayer(this));
    }

    /**
     * Returns whether the tuffie passes the usual visibility checks. A body state that isn't visible suppresses the
     * model, shadow, and name tag.
     */
    @Override
    public boolean shouldRender(@Nonnull Tuffie tuffie,
                                @Nonnull Frustum camera,
                                double camX,
                                double camY,
                                double camZ) {
        return tuffie.getBodyState().isVisible() && super.shouldRender(tuffie, camera, camX, camY, camZ);
    }

    /**
     * Scales the model to its in-game size and by the petting squish.
     */
    @Override
    protected void scale(@Nonnull Tuffie tuffie, @Nonnull PoseStack poseStack, float partialTick) {
        PetSquish.Factors petSquish = tuffie.getPetSquishFactors(partialTick);
        poseStack.scale(petSquish.xz() * MODEL_SCALE, petSquish.y() * MODEL_SCALE, petSquish.xz() * MODEL_SCALE);
    }

    @Override
    public ResourceLocation getTextureLocation(@Nonnull Tuffie tuffie) {
        return TEXTURE;
    }

}
