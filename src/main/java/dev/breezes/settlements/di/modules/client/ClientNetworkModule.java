package dev.breezes.settlements.di.modules.client;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.ClassKey;
import dagger.multibindings.IntoMap;
import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.arrival.handler.ClientBoundSettlementArrivalPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.arrival.packet.ClientBoundSettlementArrivalPacket;
import dev.breezes.settlements.infrastructure.network.features.debug.handler.ClientBoundSettlementDebugPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.debug.packet.ClientBoundSettlementDebugPacket;
import dev.breezes.settlements.infrastructure.network.features.farming.handler.ClientBoundCultivationSeedSetPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.farming.packet.ClientBoundCultivationSeedSetPacket;
import dev.breezes.settlements.infrastructure.network.features.flare.handler.ClientBoundFlarePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.flare.packet.ClientBoundFlarePacket;
import dev.breezes.settlements.infrastructure.network.features.raid.handler.ClientBoundRaidWaveBeamPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.raid.packet.ClientBoundRaidWaveBeamPacket;
import dev.breezes.settlements.infrastructure.network.features.schedule.handler.ClientBoundVillageDayTypePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.schedule.packet.ClientBoundVillageDayTypePacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookBelongingsPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookDayPlanPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookDayProgressPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookDayRecordPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookLiveFactsPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookNaturePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookPetsPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.handler.ClientBoundVillagerBookSupplyDemandPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookBelongingsPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayPlanPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayProgressPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayRecordPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookLiveFactsPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookNaturePacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookPetsPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookSupplyDemandPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.bubble.handler.ClientBoundBubbleSnapshotPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.bubble.packet.ClientBoundBubbleSnapshotPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.handler.ClientBoundHeartbeatAckUiPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.handler.ClientBoundOpenUiPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.handler.ClientBoundUiOpenRefusedPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.handler.ClientBoundUiUnavailablePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ClientBoundHeartbeatAckUiPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ClientBoundOpenUiPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ClientBoundUiOpenRefusedPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ClientBoundUiUnavailablePacket;
import dev.breezes.settlements.infrastructure.network.features.ui.toss.handler.ClientBoundItemTossPacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.toss.packet.ClientBoundItemTossPacket;

@Module
public abstract class ClientNetworkModule {

    @Binds
    @IntoMap
    @ClassKey(ClientBoundSettlementDebugPacket.class)
    abstract ClientSidePacketHandler<?> settlementDebug(ClientBoundSettlementDebugPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundBubbleSnapshotPacket.class)
    abstract ClientSidePacketHandler<?> bubbleSnapshot(ClientBoundBubbleSnapshotPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundOpenUiPacket.class)
    abstract ClientSidePacketHandler<?> openUi(ClientBoundOpenUiPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundHeartbeatAckUiPacket.class)
    abstract ClientSidePacketHandler<?> heartbeatAckUi(ClientBoundHeartbeatAckUiPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundUiOpenRefusedPacket.class)
    abstract ClientSidePacketHandler<?> openRefusedUi(ClientBoundUiOpenRefusedPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundUiUnavailablePacket.class)
    abstract ClientSidePacketHandler<?> unavailableUi(ClientBoundUiUnavailablePacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookLiveFactsPacket.class)
    abstract ClientSidePacketHandler<?> bookLiveFacts(ClientBoundVillagerBookLiveFactsPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookNaturePacket.class)
    abstract ClientSidePacketHandler<?> bookNature(ClientBoundVillagerBookNaturePacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookDayPlanPacket.class)
    abstract ClientSidePacketHandler<?> bookDayPlan(ClientBoundVillagerBookDayPlanPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookDayProgressPacket.class)
    abstract ClientSidePacketHandler<?> bookDayProgress(ClientBoundVillagerBookDayProgressPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookDayRecordPacket.class)
    abstract ClientSidePacketHandler<?> bookDayRecord(ClientBoundVillagerBookDayRecordPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookBelongingsPacket.class)
    abstract ClientSidePacketHandler<?> bookBelongings(ClientBoundVillagerBookBelongingsPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookSupplyDemandPacket.class)
    abstract ClientSidePacketHandler<?> bookSupplyDemand(ClientBoundVillagerBookSupplyDemandPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillagerBookPetsPacket.class)
    abstract ClientSidePacketHandler<?> bookPets(ClientBoundVillagerBookPetsPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundCultivationSeedSetPacket.class)
    abstract ClientSidePacketHandler<?> cultivationSeedSet(ClientBoundCultivationSeedSetPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundVillageDayTypePacket.class)
    abstract ClientSidePacketHandler<?> villageDayType(ClientBoundVillageDayTypePacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundFlarePacket.class)
    abstract ClientSidePacketHandler<?> flare(ClientBoundFlarePacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundRaidWaveBeamPacket.class)
    abstract ClientSidePacketHandler<?> raidWaveBeam(ClientBoundRaidWaveBeamPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundSettlementArrivalPacket.class)
    abstract ClientSidePacketHandler<?> settlementArrival(ClientBoundSettlementArrivalPacketHandler impl);

    @Binds
    @IntoMap
    @ClassKey(ClientBoundItemTossPacket.class)
    abstract ClientSidePacketHandler<?> itemToss(ClientBoundItemTossPacketHandler impl);

}
