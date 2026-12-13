package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.day.VillagerDayFiller;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFillerEntry;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayLimits;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

class VillagerDayPlanSnapshotCodecTest {

    @Test
    void roundtrip_todayPlanWithEveryOptionalFieldAndEveryUnionBranch_preservesSnapshot() {
        // Arrange
        VillagerDayPlanSnapshot input = VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(7)
                .plan(VillagerDayFixtures.fullPlan())
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_tomorrowPlanWithEveryOptionalFieldAbsent_preservesSnapshot() {
        // Arrange
        VillagerDayPlanSnapshot input = VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TOMORROW)
                .planSerial(0)
                .plan(VillagerDayFixtures.planBuilder().dayType(PlanDayType.REST_DAY).installedAt(null).build())
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_everyAuthorAndFillingMode_preservesPlan() {
        // Act & Assert
        for (PlanAuthor author : PlanAuthor.values()) {
            VillagerDayPlanSnapshot input = VillagerDayPlanSnapshot.builder()
                    .day(VillagerDayPlanDay.TOMORROW)
                    .planSerial(0)
                    .plan(VillagerDayFixtures.planBuilder().author(author).installedAt(null).build())
                    .build();

            Assertions.assertEquals(input, roundtrip(input), author.name());
        }
        for (AgendaGapFillingMode mode : AgendaGapFillingMode.values()) {
            VillagerDayPlanSnapshot input = VillagerDayPlanSnapshot.builder()
                    .day(VillagerDayPlanDay.TOMORROW)
                    .planSerial(0)
                    .plan(VillagerDayFixtures.planBuilder()
                            .installedAt(null)
                            .blocks(List.of(VillagerDayPlanBlock.builder()
                                    .anchor(VillagerDayFixtures.at(7_000))
                                    .filler(fillerOf(mode))
                                    .build()))
                            .behaviors(List.of(VillagerDayFixtures.behavior("fishing")))
                            .build())
                    .build();

            Assertions.assertEquals(input, roundtrip(input), mode.name());
        }
    }

    @Test
    void roundtrip_noPlan_preservesSnapshot() {
        // Arrange
        VillagerDayPlanSnapshot input = VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(0)
                .plan(null)
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void read_blockCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = planHeader();
        buffer.writeVarInt(VillagerDayLimits.MAX_BLOCKS + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayPlanSnapshotCodec.read(buffer));
    }

    @Test
    void read_chanceCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = planHeader();
        buffer.writeVarInt(0);
        buffer.writeVarInt(VillagerDayLimits.MAX_CHANCES + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayPlanSnapshotCodec.read(buffer));
    }

    @Test
    void read_behaviorKeyPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = planHeader();
        buffer.writeVarInt(0);
        buffer.writeVarInt(0);
        buffer.writeVarInt(1);
        buffer.writeUtf("k".repeat(VillagerDayLimits.MAX_BEHAVIOR_KEY_LENGTH + 1), Short.MAX_VALUE);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayPlanSnapshotCodec.read(buffer));
    }

    @Test
    void read_behaviorCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = planHeader();
        buffer.writeVarInt(0);
        buffer.writeVarInt(0);
        buffer.writeVarInt(VillagerDayLimits.MAX_PLAN_BEHAVIORS + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayPlanSnapshotCodec.read(buffer));
    }

    @Test
    void read_reasonPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = planHeader();
        buffer.writeVarInt(1);
        buffer.writeVarLong(VillagerDayFixtures.at(7_000).dayTime());
        buffer.writeBoolean(true);
        buffer.writeVarInt(0);
        buffer.writeUtf("r".repeat(VillagerDayLimits.MAX_REASON_LENGTH + 1), Short.MAX_VALUE);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayPlanSnapshotCodec.read(buffer));
    }

    @Test
    void read_fillerEntryCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = planHeader();
        buffer.writeVarInt(1);
        buffer.writeVarLong(VillagerDayFixtures.at(7_000).dayTime());
        buffer.writeBoolean(false);
        buffer.writeVarInt(0);
        buffer.writeVarInt(VillagerDayLimits.MAX_FILLER_ENTRIES + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayPlanSnapshotCodec.read(buffer));
    }

    /**
     * A tomorrow plan header ending immediately before its block count.
     */
    private static FriendlyByteBuf planHeader() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeEnum(VillagerDayPlanDay.TOMORROW);
        buffer.writeVarInt(0);
        buffer.writeBoolean(true);
        buffer.writeVarLong(VillagerDayFixtures.DAY);
        buffer.writeEnum(PlanDayType.WORK_DAY);
        buffer.writeEnum(PlanAuthor.SIS);
        buffer.writeVarLong(VillagerDayFixtures.at(6_000).dayTime());
        buffer.writeVarLong(VillagerDayFixtures.at(18_000).dayTime());
        buffer.writeBoolean(false);
        return buffer;
    }

    private static VillagerDayFiller fillerOf(AgendaGapFillingMode mode) {
        return mode == AgendaGapFillingMode.AMBIENT
                ? VillagerDayFiller.ambientOnly()
                : new VillagerDayFiller(mode,
                List.of(VillagerDayFillerEntry.ofBehavior(0), VillagerDayFillerEntry.ofBreak()));
    }

    private static VillagerDayPlanSnapshot roundtrip(VillagerDayPlanSnapshot snapshot) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        VillagerDayPlanSnapshotCodec.write(buffer, snapshot);
        return VillagerDayPlanSnapshotCodec.read(buffer);
    }

}
