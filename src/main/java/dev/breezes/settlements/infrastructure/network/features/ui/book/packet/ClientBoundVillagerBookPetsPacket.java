package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerPetsSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookPetsPacket(long sessionId,
                                                VillagerPetsSnapshot snapshot) implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookPetsPacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_pets_clientbound"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientBoundVillagerBookPetsPacket> CODEC =
            CustomPacketPayload.codec(
                    ClientBoundVillagerBookPetsPacket::write, ClientBoundVillagerBookPetsPacket::decode);

    private static ClientBoundVillagerBookPetsPacket decode(@Nonnull RegistryFriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerPetsSnapshot snapshot = VillagerPetsSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookPetsPacket(sessionId, snapshot);
    }

    private void write(@Nonnull RegistryFriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerPetsSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
