package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.di.ClientComponent;
import dev.breezes.settlements.di.SettlementsDagger;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

import javax.annotation.Nonnull;

/**
 * Client-only listener for item tag reloads that affect the villager book.
 */
@EventBusSubscriber(Dist.CLIENT)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerBookTagReloadClientEvents {

    @SubscribeEvent
    public static void onTagsUpdated(@Nonnull TagsUpdatedEvent event) {
        // Integrated servers also post a data load event, so use only the client packet's main-thread notification
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
            return;
        }
        ClientComponent client = SettlementsDagger.clientOrNull();
        if (client == null) {
            return;
        }
        client.villagerBookClientState().markItemTagsReloaded();
    }

}
