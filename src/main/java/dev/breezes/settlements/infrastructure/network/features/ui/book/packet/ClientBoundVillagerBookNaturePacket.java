package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerNatureSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookNaturePacket(long sessionId,
                                                  VillagerNatureSnapshot snapshot) implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookNaturePacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_nature_clientbound"));

    public static final StreamCodec<FriendlyByteBuf, ClientBoundVillagerBookNaturePacket> CODEC =
            CustomPacketPayload.codec(ClientBoundVillagerBookNaturePacket::write, ClientBoundVillagerBookNaturePacket::decode);

    private static ClientBoundVillagerBookNaturePacket decode(@Nonnull FriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerNatureSnapshot snapshot = VillagerNatureSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookNaturePacket(sessionId, snapshot);
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerNatureSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
