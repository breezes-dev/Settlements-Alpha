package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.application.ui.book.day.VillagerDaySnapshotPublisher;
import dev.breezes.settlements.application.ui.book.goods.VillagerGoodsSnapshotPublisher;
import dev.breezes.settlements.application.ui.sync.UiServerChannelDefinition;
import dev.breezes.settlements.application.ui.sync.session.UiSessionRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.infrastructure.minecraft.event.villager.VillagerPlanAdoptedEvent;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Map;

@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class UiSyncServerEvents {

    private final UiSessionRegistry sessionRegistry;
    private final Map<UiChannel, UiServerChannelDefinition> channelDefinitions;
    private final VillagerDaySnapshotPublisher villagerDaySnapshotPublisher;
    private final VillagerGoodsSnapshotPublisher villagerGoodsSnapshotPublisher;

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long gameTime = server.overworld().getGameTime();
        long dayTime = server.overworld().getDayTime();

        this.sessionRegistry.tickSessions(server, gameTime, dayTime, this.channelDefinitions);
    }

    @SubscribeEvent
    public void onVillagerPlanAdopted(VillagerPlanAdoptedEvent event) {
        this.villagerDaySnapshotPublisher.onPlanAdopted(event.getVillager());
    }

    @SubscribeEvent
    public void onTagsUpdated(TagsUpdatedEvent event) {
        // The cause check keeps single-player client tag updates from touching server session state
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            this.villagerGoodsSnapshotPublisher.markSupplyDemandForRebuild();
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        this.sessionRegistry.getSession(event.getEntity().getUUID())
                .ifPresent(session -> this.sessionRegistry.closeSession(session.getPlayerUuid(), session.getSessionId(), this.channelDefinitions));
    }

}
