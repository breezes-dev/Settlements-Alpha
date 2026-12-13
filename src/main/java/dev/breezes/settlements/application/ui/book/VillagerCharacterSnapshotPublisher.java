package dev.breezes.settlements.application.ui.book;

import dev.breezes.settlements.application.ui.sync.UiSnapshotPublisher;
import dev.breezes.settlements.application.ui.sync.session.UiSession;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookLiveFactsPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookNaturePacket;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Publisher for the villager book's server-side Character snapshots. It sends every snapshot on session open, then
 * checks each on its own interval and sends it again only when its value changes.
 */
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerCharacterSnapshotPublisher implements UiSnapshotPublisher {

    private static final int LIVE_FACTS_CHECK_INTERVAL_TICKS = ClockTicks.of(10).getTicksAsInt();
    // Nature can be checked less often because genes stay fixed and a persona is normally written once
    private static final int NATURE_CHECK_INTERVAL_TICKS = ClockTicks.seconds(5).getTicksAsInt();

    private final VillagerCharacterSnapshotBuilder snapshotBuilder;
    /**
     * Publish state by session ID. Not thread-safe; touched only on the server thread.
     */
    private final Long2ObjectOpenHashMap<CharacterPublishState> stateBySession = new Long2ObjectOpenHashMap<>();

    @Override
    public void onSessionOpened(@Nonnull UiSession session,
                                @Nonnull ServerPlayer player,
                                @Nonnull BaseVillager villager,
                                long gameTime,
                                long dayTime) {
        CharacterPublishState state = new CharacterPublishState();
        this.stateBySession.put(session.getSessionId(), state);
        this.publishLiveFactsIfChanged(session, player, villager, gameTime, state);
        this.publishNatureIfChanged(session, player, villager, gameTime, state);
    }

    @Override
    public void tick(@Nonnull UiSession session,
                     @Nonnull ServerPlayer player,
                     @Nonnull BaseVillager villager,
                     long gameTime,
                     long dayTime) {
        CharacterPublishState state = this.stateBySession.computeIfAbsent(session.getSessionId(),
                (long ignored) -> new CharacterPublishState());
        if (gameTime - state.lastLiveFactsCheckGameTime >= LIVE_FACTS_CHECK_INTERVAL_TICKS) {
            this.publishLiveFactsIfChanged(session, player, villager, gameTime, state);
        }
        if (gameTime - state.lastNatureCheckGameTime >= NATURE_CHECK_INTERVAL_TICKS) {
            this.publishNatureIfChanged(session, player, villager, gameTime, state);
        }
    }

    @Override
    public void onSessionClosed(@Nonnull UiSession session) {
        this.stateBySession.remove(session.getSessionId());
    }

    private void publishLiveFactsIfChanged(@Nonnull UiSession session,
                                           @Nonnull ServerPlayer player,
                                           @Nonnull BaseVillager villager,
                                           long gameTime,
                                           @Nonnull CharacterPublishState state) {
        state.lastLiveFactsCheckGameTime = gameTime;
        VillagerLiveFactsSnapshot snapshot = this.snapshotBuilder.buildLiveFacts(villager, player);
        if (snapshot.equals(state.lastSentLiveFacts)) {
            return;
        }
        PacketDistributor.sendToPlayer(player,
                new ClientBoundVillagerBookLiveFactsPacket(session.getSessionId(), snapshot));
        state.lastSentLiveFacts = snapshot;
        session.markSnapshotSent(gameTime);
    }

    private void publishNatureIfChanged(@Nonnull UiSession session,
                                        @Nonnull ServerPlayer player,
                                        @Nonnull BaseVillager villager,
                                        long gameTime,
                                        @Nonnull CharacterPublishState state) {
        state.lastNatureCheckGameTime = gameTime;
        VillagerNatureSnapshot snapshot = this.snapshotBuilder.buildNature(villager);
        if (snapshot.equals(state.lastSentNature)) {
            return;
        }
        PacketDistributor.sendToPlayer(player,
                new ClientBoundVillagerBookNaturePacket(session.getSessionId(), snapshot));
        state.lastSentNature = snapshot;
        session.markSnapshotSent(gameTime);
    }

    private static final class CharacterPublishState {

        private long lastLiveFactsCheckGameTime;
        @Nullable
        private VillagerLiveFactsSnapshot lastSentLiveFacts;
        private long lastNatureCheckGameTime;
        @Nullable
        private VillagerNatureSnapshot lastSentNature;

    }

}
