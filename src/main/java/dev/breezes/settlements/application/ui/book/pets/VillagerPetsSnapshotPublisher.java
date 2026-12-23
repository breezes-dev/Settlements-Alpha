package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.application.ui.sync.UiSnapshotPublisher;
import dev.breezes.settlements.application.ui.sync.session.UiSession;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookPetsPacket;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.CustomLog;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Publisher for the villager book's Pets snapshot. It sends the snapshot on session open, then checks it on an
 * interval and sends it again only when its value changes. Runs on the server thread.
 */
@ServerSide
@ServerScope
@CustomLog
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerPetsSnapshotPublisher implements UiSnapshotPublisher {

    private static final int CHECK_INTERVAL_TICKS = ClockTicks.seconds(1).getTicksAsInt();

    private final VillagerPetsSnapshotBuilder snapshotBuilder;
    /**
     * Publish state by session ID.
     */
    private final Long2ObjectOpenHashMap<PetsPublishState> stateBySession = new Long2ObjectOpenHashMap<>();

    @Override
    public void onSessionOpened(@Nonnull UiSession session,
                                @Nonnull ServerPlayer player,
                                @Nonnull BaseVillager villager,
                                long gameTime,
                                long dayTime) {
        PetsPublishState state = new PetsPublishState();
        this.stateBySession.put(session.getSessionId(), state);
        this.publishIfChanged(session, player, villager, gameTime, state);
    }

    @Override
    public void tick(@Nonnull UiSession session,
                     @Nonnull ServerPlayer player,
                     @Nonnull BaseVillager villager,
                     long gameTime,
                     long dayTime) {
        PetsPublishState state = this.stateBySession.computeIfAbsent(session.getSessionId(),
                (long ignored) -> new PetsPublishState());
        if (!state.stopped && gameTime - state.lastCheckGameTime >= CHECK_INTERVAL_TICKS) {
            this.publishIfChanged(session, player, villager, gameTime, state);
        }
    }

    @Override
    public void onSessionClosed(@Nonnull UiSession session) {
        this.stateBySession.remove(session.getSessionId());
    }

    /**
     * A build or send that throws stops the session's Pets packets until it closes.
     */
    private void publishIfChanged(UiSession session,
                                  ServerPlayer player,
                                  BaseVillager villager,
                                  long gameTime,
                                  PetsPublishState state) {
        state.lastCheckGameTime = gameTime;
        long sessionId = session.getSessionId();
        try {
            VillagerPetsSnapshot snapshot = this.snapshotBuilder.build(villager);
            if (snapshot.equals(state.lastSent)) {
                return;
            }
            PacketDistributor.sendToPlayer(player, new ClientBoundVillagerBookPetsPacket(sessionId, snapshot));
            state.lastSent = snapshot;
            session.markSnapshotSent(gameTime);
            log.debug("Sent Pets packet sessionId={} villagerEntityId={} pets={} petsLeftOut={} countLimits={}",
                    sessionId, villager.getId(), snapshot.pets().size(), snapshot.petsLeftOut(),
                    snapshot.countLimits().size());
        } catch (RuntimeException e) {
            // Contain the failure here to protect the server tick and keep later checks from repeating it
            state.stopped = true;
            log.error("Stopping Pets packets for sessionId={} villagerEntityId={} after the packet failed",
                    sessionId, villager.getId(), e);
        }
    }

    private static final class PetsPublishState {

        private long lastCheckGameTime;
        private boolean stopped;
        @Nullable
        private VillagerPetsSnapshot lastSent;

    }

}
