package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.day.VillagerDayDeed;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayLimits;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayReplanning;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.world.CivilDateTime;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

class VillagerDayRecordSnapshotCodecTest {

    @Test
    void roundtrip_everyOptionalFieldPresentAndBothEntryKinds_preservesSnapshot() {
        // Arrange
        VillagerDayDeed replacedPlanDeed = VillagerDayFixtures.deedBuilder()
                .behaviorIndex(0)
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .recipient(VillagerDayFixtures.recipient())
                .reason("From a plan that was replaced")
                .build();
        VillagerDayDeed deedFromTodaysPlan = VillagerDayFixtures.deedBuilder()
                .behaviorIndex(1)
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .belongsToTodaysPlan(true)
                .build();
        VillagerDayDeed neverStartedDeed = VillagerDayFixtures.deedBuilder()
                .behaviorIndex(1)
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .outcome(VillagerDayOutcome.COULD_NOT)
                .startedAt(null)
                .build();
        VillagerDayRecordSnapshot input = VillagerDayFixtures.recordBuilder()
                .coverageStartedAt(VillagerDayFixtures.at(8_000))
                .droppedEarlierEntries(true)
                .firstSequence(5)
                .entries(List.of(replacedPlanDeed, new VillagerDayReplanning(VillagerDayFixtures.at(9_000)),
                        deedFromTodaysPlan, neverStartedDeed))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing"),
                        VillagerDayFixtures.behavior("shear_sheep")))
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_everyOptionalFieldAbsentAndNoEntries_preservesSnapshot() {
        // Arrange
        VillagerDayRecordSnapshot input = VillagerDayFixtures.recordBuilder()
                .planSerial(0)
                .coverageStartedAt(null)
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_everyOriginAndOutcome_preservesDeed() {
        // Act & Assert
        for (ExecutionOrigin origin : ExecutionOrigin.values()) {
            for (VillagerDayOutcome outcome : VillagerDayOutcome.values()) {
                if (!outcome.impliesActionStarted() && origin != ExecutionOrigin.PLANNED_BLOCK_ACTION) {
                    continue;
                }
                VillagerDayDeed deed = VillagerDayFixtures.deedBuilder()
                        .origin(origin)
                        .outcome(outcome)
                        .startedAt(outcome.impliesActionStarted() ? new CivilDateTime(7_000L) : null)
                        .build();
                VillagerDayRecordSnapshot input = VillagerDayFixtures.recordBuilder()
                        .entries(List.of(deed))
                        .behaviors(List.of(VillagerDayFixtures.behavior("fishing")))
                        .build();

                Assertions.assertEquals(input, roundtrip(input), origin + " " + outcome);
            }
        }
    }

    @Test
    void roundtrip_recipientWithATranslatedAPlainAndNoName_preservesDeed() {
        // Arrange
        ActionRecipient named = ActionRecipient.builder()
                .entityTypeId("minecraft:villager")
                .name(TranslatableName.untranslated("Bram"))
                .build();
        ActionRecipient translated = ActionRecipient.builder()
                .entityTypeId("test:wolf")
                .name(TranslatableName.builder().text("Biscuit").translationKey("test.name.biscuit").build())
                .build();
        ActionRecipient unnamed = ActionRecipient.builder().entityTypeId("minecraft:pig").name(null).build();
        VillagerDayRecordSnapshot input = VillagerDayFixtures.recordBuilder()
                .entries(List.of(VillagerDayFixtures.deedBuilder().recipient(named).build(),
                        VillagerDayFixtures.deedBuilder().recipient(translated).build(),
                        VillagerDayFixtures.deedBuilder().recipient(unnamed).build()))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")))
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void read_entryCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = recordHeader();
        buffer.writeVarInt(VillagerDayLimits.MAX_RECORD_ENTRIES + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayRecordSnapshotCodec.read(buffer));
    }

    @Test
    void read_behaviorCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = recordHeader();
        buffer.writeVarInt(0);
        buffer.writeVarInt(VillagerDayLimits.MAX_RECORD_BEHAVIORS + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayRecordSnapshotCodec.read(buffer));
    }

    @Test
    void read_deedReasonPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = recordHeader();
        buffer.writeVarInt(1);
        buffer.writeBoolean(true);
        buffer.writeVarInt(0);
        buffer.writeEnum(ExecutionOrigin.PLANNED_BLOCK_ACTION);
        buffer.writeEnum(VillagerDayOutcome.FINISHED);
        buffer.writeBoolean(true);
        buffer.writeVarLong(VillagerDayFixtures.at(7_000).dayTime());
        buffer.writeVarLong(VillagerDayFixtures.at(7_500).dayTime());
        buffer.writeBoolean(false);
        buffer.writeBoolean(false);
        buffer.writeUtf("r".repeat(VillagerDayLimits.MAX_REASON_LENGTH + 1), Short.MAX_VALUE);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayRecordSnapshotCodec.read(buffer));
    }

    /**
     * A record header ending immediately before its entry count.
     */
    private static FriendlyByteBuf recordHeader() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(1);
        buffer.writeVarLong(VillagerDayFixtures.DAY);
        buffer.writeVarInt(1);
        buffer.writeBoolean(false);
        buffer.writeBoolean(false);
        buffer.writeVarInt(0);
        return buffer;
    }

    private static VillagerDayRecordSnapshot roundtrip(VillagerDayRecordSnapshot snapshot) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        VillagerDayRecordSnapshotCodec.write(buffer, snapshot);
        return VillagerDayRecordSnapshotCodec.read(buffer);
    }

}
