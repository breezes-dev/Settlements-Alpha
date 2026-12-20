package dev.breezes.settlements.infrastructure.minecraft.entities.slimes.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

import javax.annotation.Nonnull;

/**
 * Draws the slime's core at full brightness, the way the glow squid draws its body, so it shines through the shell
 * and in the dark without lighting anything around it. Draws nothing for an invisible slime.
 */
@ClientSide
public class AlchemicalSlimeCoreLayer extends RenderLayer<AlchemicalSlime, AlchemicalSlimeModel> {

    public AlchemicalSlimeCoreLayer(@Nonnull RenderLayerParent<AlchemicalSlime, AlchemicalSlimeModel> renderer) {
        super(renderer);
    }

    @Override
    public void render(@Nonnull PoseStack poseStack, @Nonnull MultiBufferSource buffer, int packedLight,
                       @Nonnull AlchemicalSlime slime, float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (slime.isInvisible()) {
            return;
        }
        this.getParentModel().renderCoreOnly(poseStack,
                buffer.getBuffer(RenderType.entityCutoutNoCull(this.getTextureLocation(slime))),
                LightTexture.FULL_BRIGHT, LivingEntityRenderer.getOverlayCoords(slime, 0.0F));
    }

}
