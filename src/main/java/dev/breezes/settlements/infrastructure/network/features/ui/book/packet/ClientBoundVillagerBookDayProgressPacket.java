package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerDayProgressSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookDayProgressPacket(long sessionId, VillagerDayProgressSnapshot snapshot)
        implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookDayProgressPacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_day_progress_clientbound"));

    public static final StreamCodec<FriendlyByteBuf, ClientBoundVillagerBookDayProgressPacket> CODEC =
            CustomPacketPayload.codec(
                    ClientBoundVillagerBookDayProgressPacket::write, ClientBoundVillagerBookDayProgressPacket::decode);

    private static ClientBoundVillagerBookDayProgressPacket decode(@Nonnull FriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerDayProgressSnapshot snapshot = VillagerDayProgressSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookDayProgressPacket(sessionId, snapshot);
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerDayProgressSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
