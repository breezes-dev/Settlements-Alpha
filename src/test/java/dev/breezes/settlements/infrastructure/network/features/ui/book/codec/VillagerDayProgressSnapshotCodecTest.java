package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBlockStanding;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.application.ui.book.day.VillagerDayLimits;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNoChanceReason;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowIdle;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowRun;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.world.CivilDateTime;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

class VillagerDayProgressSnapshotCodecTest {

    @Test
    void roundtrip_everyOptionalFieldPresent_preservesSnapshot() {
        // Arrange
        VillagerDayNowRun run = VillagerDayNowRun.builder()
                .display(fishingDisplay())
                .startedAt(new CivilDateTime(7_000L))
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .recipient(VillagerDayFixtures.recipient())
                .reason("The pond is full")
                .build();
        VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder()
                .standings(List.of(VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED)))
                .now(run)
                .openChances(List.of(false, false))
                .noChanceReason(VillagerDayNoChanceReason.ASLEEP)
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @ParameterizedTest
    @MethodSource("everyStanding")
    void roundtrip_eachStanding_preservesSnapshot(VillagerDayBlockStanding standing) {
        // Arrange
        VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder()
                .standings(List.of(standing))
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_everyOptionalFieldAbsent_preservesSnapshot() {
        // Arrange
        VillagerDayBlockStanding bareStanding = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.AHEAD)
                .build();
        VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder()
                .standings(List.of(bareStanding))
                .now(null)
                .openChances(List.of(true))
                .noChanceReason(null)
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_runWithoutOriginRecipientOrReason_preservesSnapshot() {
        // Arrange
        VillagerDayNowRun run = VillagerDayNowRun.builder()
                .display(BehaviorDisplayMetadata.builder()
                        .displayNameKey("ui.settlements.behavior.combat")
                        .iconItemId(ResourceLocation.parse("minecraft:iron_sword"))
                        .build())
                .startedAt(new CivilDateTime(7_000L))
                .origin(null)
                .recipient(null)
                .reason("")
                .build();
        VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder().now(run).build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_everyOrigin_preservesRun() {
        // Act & Assert
        for (ExecutionOrigin origin : ExecutionOrigin.values()) {
            VillagerDayNowRun run = VillagerDayNowRun.builder()
                    .display(fishingDisplay())
                    .startedAt(new CivilDateTime(7_000L))
                    .origin(origin)
                    .recipient(null)
                    .reason("Why")
                    .build();
            VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder().now(run).build();

            Assertions.assertEquals(input, roundtrip(input), origin.name());
        }
    }

    @Test
    void roundtrip_idleStateWithAndWithoutKnownBeginning_preservesSnapshot() {
        // Act & Assert
        for (VillagerDayIdleActivity activity : VillagerDayIdleActivity.values()) {
            for (CivilDateTime since : new CivilDateTime[]{null, new CivilDateTime(21_000L)}) {
                VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder()
                        .now(VillagerDayNowIdle.builder().activity(activity).since(since).build())
                        .build();

                Assertions.assertEquals(input, roundtrip(input), activity.name());
            }
        }
    }

    @Test
    void roundtrip_mixedOpenChanceFlags_preservesTheirOrder() {
        // Arrange
        VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder()
                .openChances(List.of(true, true, false))
                .build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_recipientPresentWithNullName_preservesSnapshot() {
        // Arrange
        VillagerDayNowRun run = VillagerDayNowRun.builder()
                .display(fishingDisplay())
                .startedAt(new CivilDateTime(7_000L))
                .origin(ExecutionOrigin.SITUATIONAL)
                .recipient(ActionRecipient.builder()
                        .entityTypeId("minecraft:pig")
                        .name(null)
                        .build())
                .reason("")
                .build();
        VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder().now(run).build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_recipientTypeIdThatIsNotAResourceLocation_preservesSnapshot() {
        // Arrange
        VillagerDayNowRun run = VillagerDayNowRun.builder()
                .display(fishingDisplay())
                .startedAt(new CivilDateTime(7_000L))
                .origin(ExecutionOrigin.SITUATIONAL)
                .recipient(ActionRecipient.builder()
                        .entityTypeId("Not A Resource Location!")
                        .name(null)
                        .build())
                .reason("")
                .build();
        VillagerDayProgressSnapshot input = VillagerDayFixtures.progressBuilder().now(run).build();

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void read_standingCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(1);
        buffer.writeVarInt(VillagerDayLimits.MAX_BLOCKS + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayProgressSnapshotCodec.read(buffer));
    }

    @Test
    void read_openChanceFlagCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(1);
        buffer.writeVarInt(0);
        buffer.writeBoolean(false);
        buffer.writeVarInt(VillagerDayLimits.MAX_CHANCES + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayProgressSnapshotCodec.read(buffer));
    }

    @Test
    void read_reasonPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(1);
        buffer.writeVarInt(0);
        buffer.writeBoolean(true);
        buffer.writeBoolean(true);
        buffer.writeUtf("ui.settlements.behavior.fishing");
        buffer.writeUtf("minecraft:fishing_rod");
        buffer.writeVarLong(7_000L);
        buffer.writeBoolean(true);
        buffer.writeEnum(ExecutionOrigin.PLANNED_BLOCK_ACTION);
        buffer.writeBoolean(false);
        buffer.writeUtf("r".repeat(VillagerDayLimits.MAX_REASON_LENGTH + 1), Short.MAX_VALUE);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayProgressSnapshotCodec.read(buffer));
    }

    @Test
    void read_recipientTypeIdPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(1);
        buffer.writeVarInt(0);
        buffer.writeBoolean(true);
        buffer.writeBoolean(true);
        buffer.writeUtf("ui.settlements.behavior.fishing");
        buffer.writeUtf("minecraft:fishing_rod");
        buffer.writeVarLong(7_000L);
        buffer.writeBoolean(false);
        buffer.writeBoolean(true);
        buffer.writeUtf("t".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1), Short.MAX_VALUE);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayProgressSnapshotCodec.read(buffer));
    }

    @Test
    void read_recipientNamePastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(1);
        buffer.writeVarInt(0);
        buffer.writeBoolean(true);
        buffer.writeBoolean(true);
        buffer.writeUtf("ui.settlements.behavior.fishing");
        buffer.writeUtf("minecraft:fishing_rod");
        buffer.writeVarLong(7_000L);
        buffer.writeBoolean(false);
        buffer.writeBoolean(true);
        buffer.writeUtf("minecraft:villager");
        buffer.writeBoolean(true);
        buffer.writeUtf("n".repeat(TranslatableName.MAX_LENGTH + 1), Short.MAX_VALUE);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerDayProgressSnapshotCodec.read(buffer));
    }

    private static BehaviorDisplayMetadata fishingDisplay() {
        return BehaviorDisplayMetadata.builder()
                .displayNameKey("ui.settlements.behavior.fishing")
                .iconItemId(ResourceLocation.parse("minecraft:fishing_rod"))
                .build();
    }

    private static Stream<VillagerDayBlockStanding> everyStanding() {
        List<VillagerDayBlockStanding> standings = new ArrayList<>();
        for (AgendaActionStanding actionStanding : AgendaActionStanding.values()) {
            if (actionStanding == AgendaActionStanding.ENDED) {
                continue;
            }
            boolean running = actionStanding == AgendaActionStanding.RUNNING;
            standings.add(VillagerDayBlockStanding.builder()
                    .position(actionStanding == AgendaActionStanding.SKIPPED_AT_INSTALLATION
                            ? AgendaBlockPosition.RESOLVED : AgendaBlockPosition.CURRENT)
                    .actionStanding(actionStanding)
                    .actionStartedAt(running ? new CivilDateTime(7_000L) : null)
                    .build());
        }
        for (VillagerDayOutcome outcome : VillagerDayOutcome.values()) {
            standings.add(VillagerDayFixtures.endedStanding(outcome));
        }
        return standings.stream();
    }

    private static VillagerDayProgressSnapshot roundtrip(VillagerDayProgressSnapshot snapshot) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        VillagerDayProgressSnapshotCodec.write(buffer, snapshot);
        return VillagerDayProgressSnapshotCodec.read(buffer);
    }

}
