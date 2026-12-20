package dev.breezes.settlements.infrastructure.minecraft.entities.slimes.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

import javax.annotation.Nonnull;

/**
 * Draws the slime's translucent shell over its core. An invisible slime draws nothing, except that one with the
 * glowing outline draws the shell's silhouette.
 */
@ClientSide
public class AlchemicalSlimeShellLayer extends RenderLayer<AlchemicalSlime, AlchemicalSlimeModel> {

    public AlchemicalSlimeShellLayer(@Nonnull RenderLayerParent<AlchemicalSlime, AlchemicalSlimeModel> renderer) {
        super(renderer);
    }

    @Override
    public void render(@Nonnull PoseStack poseStack, @Nonnull MultiBufferSource buffer, int packedLight,
                       @Nonnull AlchemicalSlime slime, float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        boolean drawsOutlineOnly = Minecraft.getInstance().shouldEntityAppearGlowing(slime) && slime.isInvisible();
        if (slime.isInvisible() && !drawsOutlineOnly) {
            return;
        }
        VertexConsumer consumer = drawsOutlineOnly
                ? buffer.getBuffer(RenderType.outline(this.getTextureLocation(slime)))
                : buffer.getBuffer(RenderType.entityTranslucent(this.getTextureLocation(slime)));
        this.getParentModel().renderShellOnly(poseStack, consumer, packedLight,
                LivingEntityRenderer.getOverlayCoords(slime, 0.0F));
    }

}
