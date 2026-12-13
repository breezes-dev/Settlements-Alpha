package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.book.codec.VillagerDayPlanSnapshotCodec;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import javax.annotation.Nonnull;

public record ClientBoundVillagerBookDayPlanPacket(long sessionId,
                                                   VillagerDayPlanSnapshot snapshot) implements ClientBoundPacket {

    public static final Type<ClientBoundVillagerBookDayPlanPacket> ID =
            new Type<>(ResourceLocationUtil.mod("packet_villager_book_day_plan_clientbound"));

    public static final StreamCodec<FriendlyByteBuf, ClientBoundVillagerBookDayPlanPacket> CODEC =
            CustomPacketPayload.codec(
                    ClientBoundVillagerBookDayPlanPacket::write, ClientBoundVillagerBookDayPlanPacket::decode);

    private static ClientBoundVillagerBookDayPlanPacket decode(@Nonnull FriendlyByteBuf buffer) {
        long sessionId = buffer.readLong();
        VillagerDayPlanSnapshot snapshot = VillagerDayPlanSnapshotCodec.read(buffer);
        return new ClientBoundVillagerBookDayPlanPacket(sessionId, snapshot);
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        buffer.writeLong(this.sessionId);
        VillagerDayPlanSnapshotCodec.write(buffer, this.snapshot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
