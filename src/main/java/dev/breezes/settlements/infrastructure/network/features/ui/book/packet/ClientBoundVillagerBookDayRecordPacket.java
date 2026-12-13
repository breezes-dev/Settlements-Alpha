package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerDayRecordSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookDayRecordPacket(long sessionId,
                                                     VillagerDayRecordSnapshot snapshot) implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookDayRecordPacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_day_record_clientbound"));

    public static final StreamCodec<FriendlyByteBuf, ClientBoundVillagerBookDayRecordPacket> CODEC =
            CustomPacketPayload.codec(
                    ClientBoundVillagerBookDayRecordPacket::write, ClientBoundVillagerBookDayRecordPacket::decode);

    private static ClientBoundVillagerBookDayRecordPacket decode(@Nonnull FriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerDayRecordSnapshot snapshot = VillagerDayRecordSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookDayRecordPacket(sessionId, snapshot);
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerDayRecordSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
