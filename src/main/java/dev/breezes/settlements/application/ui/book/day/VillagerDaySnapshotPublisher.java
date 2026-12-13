package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.InstalledAgenda;
import dev.breezes.settlements.application.ai.brain.IVillagerBrain;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.application.ai.execution.InstalledForegroundRun;
import dev.breezes.settlements.application.ui.sync.UiSnapshotPublisher;
import dev.breezes.settlements.application.ui.sync.session.UiSession;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.world.WorldCalendar;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayPlanPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayProgressPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayRecordPacket;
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
 * Publisher for the villager book's Day snapshots: today's plan, tomorrow's plan, progress, and the day record. It
 * sends all four when a session opens and when the villager adopts a plan, then checks the villager on an interval and
 * sends only what changed. An adult villager's session is published; a baby's gets nothing.
 * <p>
 * Within one tick the packets go out in that order, so progress and the record follow the plans they are built
 * against. A build that throws stops the session's Day packets until it closes. Confined to the server thread.
 */
@ServerSide
@ServerScope
@CustomLog
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerDaySnapshotPublisher implements UiSnapshotPublisher {

    private final VillagerDaySnapshotBuilder snapshotBuilder;
    /**
     * Publish state by session ID.
     */
    private final Long2ObjectOpenHashMap<VillagerDayPublishState> stateBySession = new Long2ObjectOpenHashMap<>();

    @Override
    public void onSessionOpened(@Nonnull UiSession session,
                                @Nonnull ServerPlayer player,
                                @Nonnull BaseVillager villager,
                                long gameTime,
                                long dayTime) {
        VillagerDayPublishState state = new VillagerDayPublishState(villager.getId());
        this.stateBySession.put(session.getSessionId(), state);
        this.checkAndPublish(session, player, villager, gameTime, state);
    }

    /**
     * Allocation-free until a send is due.
     */
    @Override
    public void tick(@Nonnull UiSession session,
                     @Nonnull ServerPlayer player,
                     @Nonnull BaseVillager villager,
                     long gameTime,
                     long dayTime) {
        VillagerDayPublishState state = this.stateBySession.get(session.getSessionId());
        if (state == null) {
            state = new VillagerDayPublishState(villager.getId());
            this.stateBySession.put(session.getSessionId(), state);
        }
        if (state.isCheckDue(gameTime)) {
            this.checkAndPublish(session, player, villager, gameTime, state);
        }
    }

    @Override
    public void onSessionClosed(@Nonnull UiSession session) {
        this.stateBySession.remove(session.getSessionId());
    }

    /**
     * Marks every open session on the villager as owing all four Day packets at the publisher's next tick. Builds and
     * sends nothing.
     */
    public void onPlanAdopted(@Nonnull BaseVillager villager) {
        int villagerEntityId = villager.getId();
        for (VillagerDayPublishState state : this.stateBySession.values()) {
            if (state.getVillagerEntityId() == villagerEntityId) {
                state.markPlanAdopted();
            }
        }
    }

    private void checkAndPublish(UiSession session,
                                 ServerPlayer player,
                                 BaseVillager villager,
                                 long gameTime,
                                 VillagerDayPublishState state) {
        // The villager's own level clock decides the calendar day, as the snapshot builder reads it
        long clockDayTime = villager.level().getDayTime();
        long calendarDay = WorldCalendar.calendarDayOf(clockDayTime);
        IVillagerBrain brain = villager.getSettlementsBrain();
        InstalledAgenda todaysAgenda = VillagerDaySnapshotBuilder.todaysAgendaOf(
                brain.agendaExecution().getInstalledAgenda(), calendarDay);
        this.observeProgressKey(state.observedProgressKey, villager, brain, todaysAgenda, clockDayTime);

        int dueSends = state.dueSends(gameTime, villager.isBaby(), calendarDay,
                VillagerDaySnapshotBuilder.planSerialOf(todaysAgenda), brain.dailyPlanning().stagedNextDayBundle(),
                brain.dayRecord().getVersion());
        if (dueSends != VillagerDayPublishState.NOTHING) {
            this.sendDue(session, player, villager, gameTime, state, dueSends);
        }
    }

    private void observeProgressKey(VillagerDayPublishState.ProgressKey key,
                                    BaseVillager villager,
                                    IVillagerBrain brain,
                                    @Nullable InstalledAgenda todaysAgenda,
                                    long clockDayTime) {
        ForegroundActionExecutionState foregroundExecution = brain.foregroundExecution();
        InstalledForegroundRun installedRun = foregroundExecution.installedRun();
        BehaviorDisplayMetadata display = foregroundExecution.displayInfo();

        key.agendaProgressVersion = todaysAgenda == null ? 0 : todaysAgenda.getProgressVersion();
        key.installedRunId = installedRun == null ? null : installedRun.getId();
        key.displayNameKey = display == null ? null : display.displayNameKey();
        key.displayIconId = display == null ? null : display.iconItemId();
        key.recordedActivity = brain.activity().getRecordedActivity();
        key.sleeping = villager.isSleeping();
        key.windowBoundariesPassed = todaysAgenda == null ? 0 : todaysAgenda.windowBoundariesPassedAt(clockDayTime);
    }

    private void sendDue(UiSession session,
                         ServerPlayer player,
                         BaseVillager villager,
                         long gameTime,
                         VillagerDayPublishState state,
                         int dueSends) {
        long sessionId = session.getSessionId();
        String packetName = "";
        try {
            if ((dueSends & VillagerDayPublishState.TODAY_PLAN) != 0) {
                packetName = "today's plan";
                VillagerDayPlanSnapshot snapshot = this.snapshotBuilder.buildTodayPlan(villager);
                PacketDistributor.sendToPlayer(player, new ClientBoundVillagerBookDayPlanPacket(sessionId, snapshot));
                this.recordSend(session, villager, packetName, snapshot.planSerial(), gameTime);
            }
            if ((dueSends & VillagerDayPublishState.TOMORROW_PLAN) != 0) {
                packetName = "tomorrow's plan";
                VillagerDayPlanSnapshot snapshot = this.snapshotBuilder.buildTomorrowPlan(villager);
                PacketDistributor.sendToPlayer(player, new ClientBoundVillagerBookDayPlanPacket(sessionId, snapshot));
                this.recordSend(session, villager, packetName, snapshot.planSerial(), gameTime);
            }
            if ((dueSends & VillagerDayPublishState.PROGRESS) != 0) {
                packetName = "progress";
                VillagerDayProgressSnapshot snapshot = this.snapshotBuilder.buildProgress(villager);
                PacketDistributor.sendToPlayer(player,
                        new ClientBoundVillagerBookDayProgressPacket(sessionId, snapshot));
                this.recordSend(session, villager, packetName, snapshot.planSerial(), gameTime);
            }
            if ((dueSends & VillagerDayPublishState.RECORD) != 0) {
                packetName = "record";
                VillagerDayRecordSnapshot snapshot = this.snapshotBuilder.buildRecord(villager);
                PacketDistributor.sendToPlayer(player, new ClientBoundVillagerBookDayRecordPacket(sessionId, snapshot));
                this.recordSend(session, villager, packetName, snapshot.planSerial(), gameTime);
            }
        } catch (RuntimeException e) {
            // A throw here would reach the server tick, and a broken villager would repeat it at every check
            state.stopSending();
            log.error("Stopping Day packets for sessionId={} villagerEntityId={} after the {} packet failed",
                    sessionId, villager.getId(), packetName, e);
            return;
        }
        state.recordSent(dueSends);
    }

    private void recordSend(UiSession session,
                            BaseVillager villager,
                            String packetName,
                            int planSerial,
                            long gameTime) {
        session.markSnapshotSent(gameTime);
        log.debug("Sent Day {} packet sessionId={} villagerEntityId={} planSerial={}",
                packetName, session.getSessionId(), villager.getId(), planSerial);
    }

}
