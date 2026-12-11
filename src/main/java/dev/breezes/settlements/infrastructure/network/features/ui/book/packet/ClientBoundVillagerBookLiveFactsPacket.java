package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerLiveFactsSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookLiveFactsPacket(long sessionId,
                                                     VillagerLiveFactsSnapshot snapshot) implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookLiveFactsPacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_live_facts_clientbound"));

    public static final StreamCodec<FriendlyByteBuf, ClientBoundVillagerBookLiveFactsPacket> CODEC =
            CustomPacketPayload.codec(ClientBoundVillagerBookLiveFactsPacket::write, ClientBoundVillagerBookLiveFactsPacket::decode);

    private static ClientBoundVillagerBookLiveFactsPacket decode(@Nonnull FriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerLiveFactsSnapshot snapshot = VillagerLiveFactsSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookLiveFactsPacket(sessionId, snapshot);
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerLiveFactsSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
