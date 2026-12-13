package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.goods.VillagerSupplyDemandSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerSupplyDemandSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookSupplyDemandPacket(long sessionId, VillagerSupplyDemandSnapshot snapshot)
        implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookSupplyDemandPacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_supply_demand_clientbound"));

    public static final StreamCodec<FriendlyByteBuf, ClientBoundVillagerBookSupplyDemandPacket> CODEC =
            CustomPacketPayload.codec(ClientBoundVillagerBookSupplyDemandPacket::write,
                    ClientBoundVillagerBookSupplyDemandPacket::decode);

    private static ClientBoundVillagerBookSupplyDemandPacket decode(@Nonnull FriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerSupplyDemandSnapshot snapshot = VillagerSupplyDemandSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookSupplyDemandPacket(sessionId, snapshot);
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerSupplyDemandSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
