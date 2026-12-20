package dev.breezes.settlements.infrastructure.minecraft.entities.slimes.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.domain.animal.PetSquish;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Renders an {@link AlchemicalSlime} with {@link AlchemicalSlimeModel}: the face in the renderer's own pass, then the
 * glowing core, then the translucent shell. The body squishes when petted and enlarges while puffed.
 */
@ClientSide
public class AlchemicalSlimeRenderer extends MobRenderer<AlchemicalSlime, AlchemicalSlimeModel> {

    private static final ResourceLocation TEXTURE = ResourceLocationUtil.mod("textures/entity/alchemical_slime.png");
    private static final float SHADOW_RADIUS = 0.25F;

    public AlchemicalSlimeRenderer(@Nonnull EntityRendererProvider.Context context) {
        super(context, new AlchemicalSlimeModel(context.bakeLayer(AlchemicalSlimeModel.LAYER)), SHADOW_RADIUS);
        // The shell goes last so its translucent pass draws over the core
        this.addLayer(new AlchemicalSlimeCoreLayer(this));
        this.addLayer(new AlchemicalSlimeShellLayer(this));
    }

    /**
     * Scales the body by the petting squish and the puff, which multiply, so a slime petted while puffed shows both.
     * The shadow grows with the puff.
     */
    @Override
    protected void scale(@Nonnull AlchemicalSlime slime, @Nonnull PoseStack poseStack, float partialTick) {
        PetSquish.Factors petSquish = slime.getPetSquishFactors(partialTick);
        float puffScale = slime.getPuffScale(partialTick);
        poseStack.scale(petSquish.xz() * puffScale, petSquish.y() * puffScale, petSquish.xz() * puffScale);
        this.shadowRadius = SHADOW_RADIUS * puffScale;
    }

    /**
     * Returns whether the slime passes the usual visibility checks. A slime waiting for its blink destination
     * suppresses the model, shadow, and name tag.
     */
    @Override
    public boolean shouldRender(@Nonnull AlchemicalSlime slime, @Nonnull Frustum camera, double camX, double camY,
                                double camZ) {
        return !slime.isHiddenWaitingForBlinkDestination() && super.shouldRender(slime, camera, camX, camY, camZ);
    }

    @Override
    public ResourceLocation getTextureLocation(@Nonnull AlchemicalSlime slime) {
        return TEXTURE;
    }

}
