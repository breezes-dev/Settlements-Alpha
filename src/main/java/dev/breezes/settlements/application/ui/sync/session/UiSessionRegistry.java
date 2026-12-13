package dev.breezes.settlements.application.ui.sync.session;

import dev.breezes.settlements.application.ui.sync.UiServerChannelDefinition;
import dev.breezes.settlements.application.ui.sync.UiSnapshotPublisher;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ClientBoundUiUnavailablePacket;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.CustomLog;
import lombok.NoArgsConstructor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@ServerSide
@ServerScope
@NoArgsConstructor(onConstructor_ = @Inject)
@CustomLog
public final class UiSessionRegistry {

    private static final long HEARTBEAT_TIMEOUT_TICKS = ClockTicks.seconds(4).getTicks();

    private final AtomicLong sessionIdGenerator = new AtomicLong(1000L);
    private final ConcurrentHashMap<UUID, UiSession> sessionsByPlayer = new ConcurrentHashMap<>();

    public UiSession startOrReplaceSession(@Nonnull ServerPlayer player,
                                           @Nonnull UiChannel channel,
                                           int villagerEntityId,
                                           long gameTime,
                                           @Nonnull Map<UiChannel, UiServerChannelDefinition> channelDefinitions) {
        UUID playerUuid = player.getUUID();
        long sessionId = this.sessionIdGenerator.incrementAndGet();

        UiSession nextSession = UiSession.builder()
                .sessionId(sessionId)
                .channel(channel)
                .playerUuid(playerUuid)
                .villagerEntityId(villagerEntityId)
                .openedAtGameTime(gameTime)
                .lastSentGameTime(gameTime)
                .lastClientAckOrKeepAliveGameTime(gameTime)
                .build();

        UiSession previousSession = this.sessionsByPlayer.put(playerUuid, nextSession);
        if (previousSession == null) {
            log.debug("Created ui sessionId={} channel={} player={} villagerEntityId={}", sessionId, channel, playerUuid, villagerEntityId);
        } else {
            log.debug("Replaced ui session player={} oldSessionId={} newSessionId={} channel={} villagerEntityId={}",
                    playerUuid, previousSession.getSessionId(), sessionId, channel, villagerEntityId);
            notifyPublishersOfSessionClose(previousSession, channelDefinitions);
        }

        return nextSession;
    }

    public boolean isSessionStale(@Nonnull UUID playerUuid, long sessionId) {
        return this.getSession(playerUuid)
                .map(session -> session.getSessionId() != sessionId)
                .orElse(true);
    }

    public void closeSession(@Nonnull UUID playerUuid,
                             long sessionId,
                             @Nonnull Map<UiChannel, UiServerChannelDefinition> channelDefinitions) {
        this.sessionsByPlayer.computeIfPresent(playerUuid, (uuid, currentSession) -> {
            if (currentSession.getSessionId() != sessionId) {
                return currentSession;
            }
            notifyPublishersOfSessionClose(currentSession, channelDefinitions);
            return null;
        });
    }

    public void recordHeartbeat(@Nonnull UUID playerUuid, long sessionId, long gameTime) {
        this.sessionsByPlayer.computeIfPresent(playerUuid, (uuid, currentSession) -> {
            if (currentSession.getSessionId() == sessionId) {
                currentSession.markClientKeepAlive(gameTime);
            }
            return currentSession;
        });
    }

    public Optional<UiSession> getSession(@Nonnull UUID playerUuid) {
        return Optional.ofNullable(this.sessionsByPlayer.get(playerUuid));
    }

    /**
     * Ends invalid sessions and sends the reason to their players if still online. Ticks the publishers of remaining
     * sessions.
     */
    public void tickSessions(@Nonnull MinecraftServer server,
                             long gameTime,
                             long dayTime,
                             @Nonnull Map<UiChannel, UiServerChannelDefinition> channelDefinitions) {
        for (UiSession session : this.sessionsByPlayer.values()) {
            UiServerChannelDefinition definition = getDefinition(session, channelDefinitions);
            ServerPlayer player = server.getPlayerList().getPlayer(session.getPlayerUuid());
            BaseVillager villager = findLiveVillager(player, session.getVillagerEntityId());

            String endReasonKey = findEndReasonKey(session, definition, gameTime, player, villager);
            if (endReasonKey != null) {
                this.endSession(session, player, endReasonKey, channelDefinitions);
                continue;
            }

            // Avoid allocating a publisher iterator for each active session on every server tick
            List<UiSnapshotPublisher> publishers = definition.getSnapshotPublishers();
            for (int index = 0; index < publishers.size(); index++) {
                publishers.get(index).tick(session, player, villager, gameTime, dayTime);
            }
        }
    }

    private void endSession(@Nonnull UiSession session,
                            @Nullable ServerPlayer player,
                            @Nonnull String unavailableReasonKey,
                            @Nonnull Map<UiChannel, UiServerChannelDefinition> channelDefinitions) {
        if (!this.sessionsByPlayer.remove(session.getPlayerUuid(), session)) {
            return;
        }

        log.debug("Removed ui sessionId={} channel={} player={}", session.getSessionId(), session.getChannel(), session.getPlayerUuid());
        notifyPublishersOfSessionClose(session, channelDefinitions);
        if (player != null) {
            PacketDistributor.sendToPlayer(player,
                    new ClientBoundUiUnavailablePacket(session.getChannel(), session.getSessionId(), unavailableReasonKey));
        }
    }

    @Nullable
    private static String findEndReasonKey(@Nonnull UiSession session,
                                           @Nonnull UiServerChannelDefinition definition,
                                           long gameTime,
                                           @Nullable ServerPlayer player,
                                           @Nullable BaseVillager villager) {
        if (isSessionTimedOut(session, gameTime) || player == null || villager == null) {
            return definition.getDefaultUnavailableReasonKey();
        }

        return definition.getValidator().validate(villager).orElse(null);
    }

    @Nullable
    private static BaseVillager findLiveVillager(@Nullable ServerPlayer player, int villagerEntityId) {
        if (player == null) {
            return null;
        }
        if (player.serverLevel().getEntity(villagerEntityId) instanceof BaseVillager villager
                && villager.isAlive() && !villager.isRemoved()) {
            return villager;
        }
        return null;
    }

    private static void notifyPublishersOfSessionClose(@Nonnull UiSession session,
                                                       @Nonnull Map<UiChannel, UiServerChannelDefinition> definitions) {
        for (UiSnapshotPublisher publisher : getDefinition(session, definitions).getSnapshotPublishers()) {
            publisher.onSessionClosed(session);
        }
    }

    private static UiServerChannelDefinition getDefinition(@Nonnull UiSession session,
                                                           @Nonnull Map<UiChannel, UiServerChannelDefinition> definitions) {
        UiServerChannelDefinition definition = definitions.get(session.getChannel());
        if (definition == null) {
            throw new IllegalStateException("Missing UiServerChannelDefinition for " + session.getChannel());
        }
        return definition;
    }

    private static boolean isSessionTimedOut(@Nonnull UiSession session, long gameTime) {
        return (gameTime - session.getLastClientAckOrKeepAliveGameTime()) > HEARTBEAT_TIMEOUT_TICKS;
    }

}
