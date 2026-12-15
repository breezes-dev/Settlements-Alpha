package dev.breezes.settlements.infrastructure.minecraft.entities.slimes.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.model.SlimeModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.SlimeOuterLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import javax.annotation.Nonnull;

/**
 * Renders an {@link AlchemicalSlime} with the vanilla slime's inner body and translucent outer shell, and squashes and
 * stretches the body about its feet as the slime lands and takes off, and squishes it when petted.
 */
public class AlchemicalSlimeRenderer extends MobRenderer<AlchemicalSlime, SlimeModel<AlchemicalSlime>> {

    private static final ResourceLocation TEXTURE = ResourceLocationUtil.mod("textures/entity/alchemical_slime.png");
    private static final float SHADOW_RADIUS = 0.25F;
    private static final float HEIGHT_SCALE_PER_STRETCH = 0.67F;

    public AlchemicalSlimeRenderer(@Nonnull EntityRendererProvider.Context context) {
        super(context, new SlimeModel<>(context.bakeLayer(ModelLayers.SLIME)), SHADOW_RADIUS);
        this.addLayer(new SlimeOuterLayer<>(this, context.getModelSet()));
    }

    /**
     * Scales the body so its volume stays constant: it widens as it flattens and narrows as it stretches. The petting
     * squish multiplies on top, so a slime petted mid-hop shows both.
     */
    @Override
    protected void scale(@Nonnull AlchemicalSlime slime, @Nonnull PoseStack poseStack, float partialTick) {
        PetSquish.Factors petSquish = slime.getPetSquishFactors(partialTick);
        float heightScale = 1.0F + slime.getBodyStretch(partialTick) * HEIGHT_SCALE_PER_STRETCH;
        float widthScale = 1.0F / Mth.sqrt(heightScale);
        poseStack.scale(widthScale * petSquish.xz(), heightScale * petSquish.y(), widthScale * petSquish.xz());
    }

    /**
     * Returns whether the slime passes the usual visibility checks. A pending blink suppresses the model, shadow,
     * and name tag.
     */
    @Override
    public boolean shouldRender(@Nonnull AlchemicalSlime slime, @Nonnull Frustum camera, double camX, double camY,
                                double camZ) {
        return !slime.isBlinkPending() && super.shouldRender(slime, camera, camX, camY, camZ);
    }

    @Override
    public ResourceLocation getTextureLocation(@Nonnull AlchemicalSlime slime) {
        return TEXTURE;
    }

}
