package dev.breezes.settlements.infrastructure.minecraft.entities.wolves.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.infrastructure.minecraft.entities.wolves.SettlementsWolf;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Wolf;

import javax.annotation.Nonnull;

/**
 * Draws the mud over a dirty Settlements wolf.
 */
@ClientSide
class SettlementsWolfMudLayer extends RenderLayer<Wolf, WolfModel<Wolf>> {

    private static final ResourceLocation TEXTURE = ResourceLocationUtil.mod("textures/entity/wolf_mud.png");

    SettlementsWolfMudLayer(@Nonnull RenderLayerParent<Wolf, WolfModel<Wolf>> renderer) {
        super(renderer);
    }

    @Override
    public void render(@Nonnull PoseStack poseStack,
                       @Nonnull MultiBufferSource buffer,
                       int packedLight,
                       @Nonnull Wolf wolf,
                       float limbSwing,
                       float limbSwingAmount,
                       float partialTick,
                       float ageInTicks,
                       float netHeadYaw,
                       float headPitch) {
        if (wolf.isInvisible() || !(wolf instanceof SettlementsWolf settlementsWolf) || !settlementsWolf.isDirty()) {
            return;
        }

        renderColoredCutoutModel(this.getParentModel(), TEXTURE, poseStack, buffer, packedLight, wolf, -1);
    }

}
