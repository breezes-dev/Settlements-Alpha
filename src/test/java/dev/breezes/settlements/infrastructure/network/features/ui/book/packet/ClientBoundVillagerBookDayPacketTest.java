package dev.breezes.settlements.infrastructure.network.features.ui.book.packet;

import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ClientBoundVillagerBookDayPacketTest {

    private static final int PLAN_BUDGET_BYTES = 256 * 1024;
    private static final int PROGRESS_BUDGET_BYTES = 4 * 1024;
    private static final int RECORD_BUDGET_BYTES = 256 * 1024;

    @Test
    void planPacket_atEveryCap_roundtripsWithinItsBudget() {
        // Arrange
        VillagerDayPlanSnapshot snapshot = VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(Integer.MAX_VALUE)
                .plan(VillagerDayFixtures.planAtEveryCap())
                .build();
        ClientBoundVillagerBookDayPlanPacket packet = new ClientBoundVillagerBookDayPlanPacket(12L, snapshot);

        // Act
        FriendlyByteBuf buffer = encode(ClientBoundVillagerBookDayPlanPacket.CODEC, packet);
        int size = buffer.readableBytes();

        // Assert
        Assertions.assertTrue(size <= PLAN_BUDGET_BYTES, "plan packet size " + size);
        Assertions.assertEquals(packet, ClientBoundVillagerBookDayPlanPacket.CODEC.decode(buffer));
        Assertions.assertEquals(0, buffer.readableBytes());
    }

    @Test
    void progressPacket_atEveryCap_roundtripsWithinItsBudget() {
        // Arrange
        VillagerDayProgressSnapshot snapshot = VillagerDayFixtures.progressAtEveryCap();
        ClientBoundVillagerBookDayProgressPacket packet = new ClientBoundVillagerBookDayProgressPacket(12L, snapshot);

        // Act
        FriendlyByteBuf buffer = encode(ClientBoundVillagerBookDayProgressPacket.CODEC, packet);
        int size = buffer.readableBytes();

        // Assert
        Assertions.assertTrue(size <= PROGRESS_BUDGET_BYTES, "progress packet size " + size);
        Assertions.assertEquals(packet, ClientBoundVillagerBookDayProgressPacket.CODEC.decode(buffer));
        Assertions.assertEquals(0, buffer.readableBytes());
    }

    @Test
    void recordPacket_atEveryCap_roundtripsWithinItsBudget() {
        // Arrange
        VillagerDayRecordSnapshot snapshot = VillagerDayFixtures.recordAtEveryCap();
        ClientBoundVillagerBookDayRecordPacket packet = new ClientBoundVillagerBookDayRecordPacket(12L, snapshot);

        // Act
        FriendlyByteBuf buffer = encode(ClientBoundVillagerBookDayRecordPacket.CODEC, packet);
        int size = buffer.readableBytes();

        // Assert
        Assertions.assertTrue(size <= RECORD_BUDGET_BYTES, "record packet size " + size);
        Assertions.assertEquals(packet, ClientBoundVillagerBookDayRecordPacket.CODEC.decode(buffer));
        Assertions.assertEquals(0, buffer.readableBytes());
    }

    private static <T> FriendlyByteBuf encode(StreamCodec<FriendlyByteBuf, T> codec, T packet) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        codec.encode(buffer, packet);
        return buffer;
    }

}
