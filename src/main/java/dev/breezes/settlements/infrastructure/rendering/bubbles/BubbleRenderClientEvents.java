package dev.breezes.settlements.infrastructure.rendering.bubbles;

import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.rendering.highlight.SupplementaryEntityPass;
import dev.breezes.settlements.presentation.ui.ClientSurfaceSuppression;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

@EventBusSubscriber(Dist.CLIENT)
public class BubbleRenderClientEvents {

    @SubscribeEvent
    public static <T extends LivingEntity> void onEntityRender(RenderLivingEvent.Post<T, ? extends EntityModel<T>> event) {
        Minecraft minecraftClient = Minecraft.getInstance();
        Player player = minecraftClient.player;
        if (player == null) {
            return;
        }

        LivingEntity entity = event.getEntity();
        if (!(entity instanceof BaseVillager villager) || entity.isInvisibleTo(player)) {
            return;
        }

        // A supplementary pass renders the same villager again, and would draw its bubbles into the effect buffer
        if (event.getMultiBufferSource() instanceof SupplementaryEntityPass) {
            return;
        }

        if (ClientSurfaceSuppression.isChatBubblesSuppressed(minecraftClient)) {
            return;
        }

        BubbleManager bubbleManager = villager.getBubbleManager();
        bubbleManager.removeExpiredBubbles(villager.level().getGameTime());

        RenderParameter parameter = RenderParameter.builder()
                .entity(villager)
                .partialTick(event.getPartialTick())
                .observer(player)
                .buffer(event.getMultiBufferSource())
                .poseStack(event.getPoseStack())
                .renderDispatcher(minecraftClient.getEntityRenderDispatcher())
                .hasVisualFocus(event.getEntity() == minecraftClient.crosshairPickEntity)
                .packedLight(event.getPackedLight())
                .build();
        bubbleManager.render(parameter);
    }

}
