package dev.breezes.settlements.application.ui.book.goods;

import dev.breezes.settlements.application.economy.VillagerWallet;
import dev.breezes.settlements.application.ui.sync.UiSnapshotPublisher;
import dev.breezes.settlements.application.ui.sync.session.UiSession;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookBelongingsPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookSupplyDemandPacket;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.CustomLog;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;

/**
 * Publisher for the villager book's Goods snapshots, with the same rules for adults and babies. Confined to the
 * server thread.
 */
@ServerSide
@ServerScope
@CustomLog
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerGoodsSnapshotPublisher implements UiSnapshotPublisher {

    private final VillagerGoodsSnapshotBuilder snapshotBuilder;
    private final VillagerWallet wallet;
    /**
     * Publish state by session ID.
     */
    private final Long2ObjectOpenHashMap<VillagerGoodsPublishState> stateBySession = new Long2ObjectOpenHashMap<>();

    /**
     * Sends the initial belongings and supply and demand snapshots, in that order, and schedules the next check.
     */
    @Override
    public void onSessionOpened(@Nonnull UiSession session,
                                @Nonnull ServerPlayer player,
                                @Nonnull BaseVillager villager,
                                long gameTime,
                                long dayTime) {
        VillagerGoodsPublishState state = new VillagerGoodsPublishState();
        this.stateBySession.put(session.getSessionId(), state);
        this.checkAndPublish(session, player, villager, gameTime, state);
    }

    /**
     * Checks for belongings and supply and demand updates on the session's schedule. The check is allocation-free when
     * both snapshots have been sent, the inputs are unchanged, and no reload is pending.
     */
    @Override
    public void tick(@Nonnull UiSession session,
                     @Nonnull ServerPlayer player,
                     @Nonnull BaseVillager villager,
                     long gameTime,
                     long dayTime) {
        VillagerGoodsPublishState state = this.stateBySession.get(session.getSessionId());
        if (state == null) {
            state = new VillagerGoodsPublishState();
            this.stateBySession.put(session.getSessionId(), state);
        }
        if (state.isCheckDue(gameTime)) {
            this.checkAndPublish(session, player, villager, gameTime, state);
        }
    }

    /**
     * Marks every open session to rebuild supply and demand at its next check. Builds and sends nothing immediately.
     */
    public void markSupplyDemandForRebuild() {
        // A reload can change catalog entries and tag membership without changing the checked inputs
        for (VillagerGoodsPublishState state : this.stateBySession.values()) {
            state.markSupplyDemandForRebuild();
        }
    }

    @Override
    public void onSessionClosed(@Nonnull UiSession session) {
        this.stateBySession.remove(session.getSessionId());
    }

    /**
     * Schedules the next check and builds each snapshot if an input changed or the snapshot has yet to be sent.
     * A pending reload also forces a supply and demand build when sending is active.
     */
    private void checkAndPublish(UiSession session,
                                 ServerPlayer player,
                                 BaseVillager villager,
                                 long gameTime,
                                 VillagerGoodsPublishState state) {
        state.scheduleNextCheck(gameTime);

        int purseEmeralds = this.wallet.getBalance(villager);
        int backpackVersion = villager.getSettlementsInventory().getBackpackVersion();
        if (state.recordBelongingsInputsAndCheckBuildDue(purseEmeralds, backpackVersion)) {
            this.publishBelongings(session, player, villager, gameTime, state);
        }

        // A belongings failure that stops Goods publishing leaves any pending reload mark in place
        if (state.isStopped()) {
            return;
        }
        if (state.recordSupplyDemandInputsAndCheckBuildDue(villager.getProfession(), backpackVersion)) {
            this.publishSupplyDemand(session, player, villager, gameTime, state);
        }
    }

    /**
     * Sends belongings if they differ from the last snapshot sent or this is the first send. A build or send that
     * throws stops the session's Goods packets until it closes.
     */
    private void publishBelongings(UiSession session,
                                   ServerPlayer player,
                                   BaseVillager villager,
                                   long gameTime,
                                   VillagerGoodsPublishState state) {
        long sessionId = session.getSessionId();
        try {
            VillagerBelongingsSnapshot snapshot = this.snapshotBuilder.buildBelongings(villager);
            if (!state.differsFromLastSentBelongings(snapshot)) {
                return;
            }
            PacketDistributor.sendToPlayer(player, new ClientBoundVillagerBookBelongingsPacket(sessionId, snapshot));
            state.recordBelongingsSent(snapshot);
            session.markSnapshotSent(gameTime);
            log.debug("Sent Goods belongings packet sessionId={} villagerEntityId={} kinds={} kindsLeftOut={} purse={}",
                    sessionId, villager.getId(), snapshot.kinds().size(), snapshot.kindsLeftOut(),
                    snapshot.purseEmeralds());
        } catch (RuntimeException e) {
            // Contain the failure here to protect the server tick and keep later checks from repeating it
            state.stopSending();
            log.error("Stopping Goods packets for sessionId={} villagerEntityId={} after the belongings packet failed",
                    sessionId, villager.getId(), e);
        }
    }

    /**
     * Sends supply and demand if they differ from the last snapshot sent or this is the first send. A build or send
     * that throws stops the session's Goods packets until it closes.
     */
    private void publishSupplyDemand(UiSession session,
                                     ServerPlayer player,
                                     BaseVillager villager,
                                     long gameTime,
                                     VillagerGoodsPublishState state) {
        long sessionId = session.getSessionId();
        try {
            VillagerSupplyDemandSnapshot snapshot = this.snapshotBuilder.buildSupplyDemand(villager);
            if (!state.differsFromLastSentSupplyDemand(snapshot)) {
                return;
            }
            PacketDistributor.sendToPlayer(player, new ClientBoundVillagerBookSupplyDemandPacket(sessionId, snapshot));
            state.recordSupplyDemandSent(snapshot);
            session.markSnapshotSent(gameTime);
            log.debug("Sent Goods supply and demand packet sessionId={} villagerEntityId={} offers={} needs={}",
                    sessionId, villager.getId(), snapshot.offers().size(), snapshot.needs().size());
        } catch (RuntimeException e) {
            // Contain the failure here to protect the server tick and keep later checks from repeating it
            state.stopSending();
            log.error("Stopping Goods packets for sessionId={} villagerEntityId={} after the supply and demand packet "
                    + "failed", sessionId, villager.getId(), e);
        }
    }

}
