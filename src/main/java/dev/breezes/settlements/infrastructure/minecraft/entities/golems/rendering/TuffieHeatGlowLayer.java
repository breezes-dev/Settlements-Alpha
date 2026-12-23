package dev.breezes.settlements.infrastructure.minecraft.entities.golems.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import javax.annotation.Nonnull;

/**
 * Draws the glow of a hot tuffie's grooves, and of its cracks while it is cracked, additively and at full brightness.
 * The glow cools from yellow through orange and red, then dims to nothing.
 */
@ClientSide
class TuffieHeatGlowLayer extends RenderLayer<Tuffie, TuffieModel> {

    private static final ResourceLocation GROOVE_GLOW_TEXTURE =
            ResourceLocationUtil.mod("textures/entity/tuffie_hot_glow.png");
    private static final ResourceLocation CRACK_GLOW_TEXTURE =
            ResourceLocationUtil.mod("textures/entity/tuffie_cracks_glow.png");

    // The glow's color from cold to full heat, at evenly spaced heat left. The textures are painted at full heat
    private static final float[][] RAMP_COLORS = {
            {70.0F, 22.0F, 14.0F},
            {140.0F, 36.0F, 16.0F},
            {210.0F, 80.0F, 25.0F},
            {250.0F, 146.0F, 38.0F},
            {255.0F, 216.0F, 100.0F}
    };

    TuffieHeatGlowLayer(@Nonnull RenderLayerParent<Tuffie, TuffieModel> renderer) {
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

        int tint = glowTint(heatLeft);
        this.renderGlow(GROOVE_GLOW_TEXTURE, poseStack, buffer, tint);
        if (tuffie.isCracked()) {
            this.renderGlow(CRACK_GLOW_TEXTURE, poseStack, buffer, tint);
        }
    }

    private void renderGlow(ResourceLocation texture, PoseStack poseStack, MultiBufferSource buffer, int tint) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.eyes(texture));
        this.getParentModel().renderToBuffer(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                tint);
    }

    /**
     * Returns the ARGB color that multiplies the full-heat glow textures at the given heat left.
     */
    private static int glowTint(float heatLeft) {
        float rampPosition = Mth.clamp(heatLeft, 0.0F, 1.0F) * (RAMP_COLORS.length - 1);
        int lowerStop = Math.min((int) rampPosition, RAMP_COLORS.length - 2);
        float progress = rampPosition - lowerStop;
        // Over the last 15% of the heat, the glow dims to nothing
        float dimming = Math.min(1.0F, heatLeft / 0.15F);
        return FastColor.ARGB32.color(255,
                tintChannel(0, lowerStop, progress, dimming),
                tintChannel(1, lowerStop, progress, dimming),
                tintChannel(2, lowerStop, progress, dimming));
    }

    private static int tintChannel(int channel, int lowerStop, float progress, float dimming) {
        float rampColor = Mth.lerp(progress, RAMP_COLORS[lowerStop][channel], RAMP_COLORS[lowerStop + 1][channel]);
        float fullHeatColor = RAMP_COLORS[RAMP_COLORS.length - 1][channel];
        return Math.round(rampColor / fullHeatColor * dimming * 255.0F);
    }

}
