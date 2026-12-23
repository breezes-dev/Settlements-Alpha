package dev.breezes.settlements.infrastructure.minecraft.entities.golems.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

import javax.annotation.Nonnull;

/**
 * Draws the hot rock over a hot tuffie, fading back to the tuff as it cools. It is lit like the body and flashes with
 * the body's hurt overlay.
 */
@ClientSide
class TuffieHotRockLayer extends RenderLayer<Tuffie, TuffieModel> {

    private static final ResourceLocation TEXTURE = ResourceLocationUtil.mod("textures/entity/tuffie_hot.png");

    TuffieHotRockLayer(@Nonnull RenderLayerParent<Tuffie, TuffieModel> renderer) {
        super(renderer);
    }

    @Override
    public void render(@Nonnull PoseStack poseStack,
                       @Nonnull MultiBufferSource buffer,
                       int packedLight,
                       @Nonnull Tuffie tuffie,
                       float limbSwing,
                       float limbSwingAmount,
                       float partialTick,
                       float ageInTicks,
                       float netHeadYaw,
                       float headPitch) {
        float heatLeft = tuffie.getHeatLeft(partialTick);
        if (tuffie.isInvisible() || heatLeft <= 0.0F) {
            return;
        }

        int alpha = Math.round((float) Math.sqrt(heatLeft) * 255.0F);
        this.getParentModel().renderToBuffer(poseStack, buffer.getBuffer(RenderType.entityTranslucent(TEXTURE)),
                packedLight, LivingEntityRenderer.getOverlayCoords(tuffie, 0.0F),
                FastColor.ARGB32.color(alpha, 255, 255, 255));
    }

}
