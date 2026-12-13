package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.goods.VillagerBelongingsSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerBelongingsSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookBelongingsPacket(long sessionId,
                                                      VillagerBelongingsSnapshot snapshot) implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookBelongingsPacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_belongings_clientbound"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientBoundVillagerBookBelongingsPacket> CODEC =
            CustomPacketPayload.codec(
                    ClientBoundVillagerBookBelongingsPacket::write, ClientBoundVillagerBookBelongingsPacket::decode);

    private static ClientBoundVillagerBookBelongingsPacket decode(@Nonnull RegistryFriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerBelongingsSnapshot snapshot = VillagerBelongingsSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookBelongingsPacket(sessionId, snapshot);
    }

    private void write(@Nonnull RegistryFriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerBelongingsSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
