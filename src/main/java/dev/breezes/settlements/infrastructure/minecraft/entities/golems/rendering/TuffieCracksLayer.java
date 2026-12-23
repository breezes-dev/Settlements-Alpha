package dev.breezes.settlements.infrastructure.minecraft.entities.golems.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Draws the cracks over a cracked tuffie, as the iron golem's crackiness layer does.
 */
@ClientSide
class TuffieCracksLayer extends RenderLayer<Tuffie, TuffieModel> {

    private static final ResourceLocation TEXTURE = ResourceLocationUtil.mod("textures/entity/tuffie_cracks.png");

    TuffieCracksLayer(@Nonnull RenderLayerParent<Tuffie, TuffieModel> renderer) {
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
        if (tuffie.isInvisible() || !tuffie.isCracked()) {
            return;
        }

        renderColoredCutoutModel(this.getParentModel(), TEXTURE, poseStack, buffer, packedLight, tuffie, -1);
    }

}
