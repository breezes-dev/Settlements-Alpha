package dev.breezes.settlements.infrastructure.minecraft.attachments;

import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingStatus;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SettlementFoundingStatusCodecTest {

    private static final UUID ASHFORD = new UUID(1L, 2L);

    private static final BlockPos BELL = new BlockPos(10, -12, -20);
    private static final BlockPos OTHER_BELL = new BlockPos(11, 70, -21);

    @ParameterizedTest
    @EnumSource(SettlementFoundingStatus.Stage.class)
    void roundTrip_keepsEveryStage_withAndWithoutASharedSettlement(SettlementFoundingStatus.Stage stage) {
        // Arrange
        Map<BlockPos, SettlementFoundingStatus> statuses = Map.of(
                BELL, status(stage, ASHFORD),
                OTHER_BELL, status(stage, null));

        // Act
        Map<BlockPos, SettlementFoundingStatus> decoded = roundTrip(statuses);

        // Assert
        assertEquals(statuses, decoded);
    }

    @Test
    void decodedStatuses_cannotBeChanged() {
        // Act
        Map<BlockPos, SettlementFoundingStatus> decoded =
                roundTrip(Map.of(BELL, status(SettlementFoundingStatus.Stage.GATHERING, null)));

        // Assert
        assertThrows(UnsupportedOperationException.class, decoded::clear);
    }

    private static SettlementFoundingStatus status(SettlementFoundingStatus.Stage stage, @Nullable UUID sharedId) {
        return SettlementFoundingStatus.builder()
                .unassignedVillagers(1)
                .stage(stage)
                .membersOfOtherSettlements(3)
                .sharedOtherSettlementId(sharedId)
                .build();
    }

    private static Map<BlockPos, SettlementFoundingStatus> roundTrip(Map<BlockPos, SettlementFoundingStatus> statuses) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        SettlementFoundingStatusCodec.BY_BELL_STREAM_CODEC.encode(buffer, statuses);
        return SettlementFoundingStatusCodec.BY_BELL_STREAM_CODEC.decode(buffer);
    }

}
