package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.di.ClientComponent;
import dev.breezes.settlements.di.SettlementsDagger;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ServerBoundOpenUiPacket;
import dev.breezes.settlements.presentation.ui.book.VillagerBookScreen;
import dev.breezes.settlements.presentation.ui.keybindings.SettlementsKeyMappings;
import dev.breezes.settlements.presentation.ui.sync.UiClientState;
import dev.breezes.settlements.shared.util.VillagerRaycastUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import java.util.Objects;
import java.util.Optional;

/**
 * Handles the villager book key for the villager under the crosshair. It opens the book with its pages loading before
 * sending the request for villager data, so the server's answer finds the book already open.
 */
@EventBusSubscriber(Dist.CLIENT)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerBookClientGameEvents {

    private static final double VILLAGER_REACH = 15.0;
    private static final String NO_VILLAGER_IN_RANGE_KEY = "ui.settlements.book.no_villager_in_range";
    private static final String DEFAULT_VILLAGER_NAME_KEY = "ui.settlements.book.default_name";

    @SubscribeEvent
    public static void onClientTick(@Nonnull ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }

        while (SettlementsKeyMappings.OPEN_VILLAGER_BOOK.consumeClick()) {
            if (minecraft.screen != null) {
                continue;
            }

            Optional<EntityHitResult> hitResult = VillagerRaycastUtil.raycastVillagerTarget(minecraft.player, VILLAGER_REACH);
            if (hitResult.isEmpty()) {
                minecraft.player.displayClientMessage(Component.translatable(NO_VILLAGER_IN_RANGE_KEY), true);
                continue;
            }

            Entity villager = hitResult.get().getEntity();
            // The name pool names villagers through their custom name
            Component villagerName = Objects.requireNonNullElseGet(villager.getCustomName(),
                    () -> Component.translatable(DEFAULT_VILLAGER_NAME_KEY));
            // Read the age on the client so the book can choose its spreads before the server replies
            boolean villagerBaby = villager instanceof LivingEntity livingVillager && livingVillager.isBaby();
            ClientComponent client = SettlementsDagger.client();
            UiClientState uiClientState = client.uiClientState();
            long requestId = uiClientState.beginPendingOpen(UiChannel.VILLAGER_BOOK);
            minecraft.setScreen(new VillagerBookScreen(villagerName, villager.getId(), requestId,
                    villagerBaby, client.villagerBookClientState(), uiClientState));
            PacketDistributor.sendToServer(new ServerBoundOpenUiPacket(UiChannel.VILLAGER_BOOK, requestId, villager.getId()));
            break;
        }
    }

}
