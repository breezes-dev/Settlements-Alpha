package dev.breezes.settlements.infrastructure.minecraft.attachments;

import com.mojang.serialization.DataResult;
import dev.breezes.settlements.domain.ai.planning.DatedSleepSchedule;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerSleepScheduleAttachmentCodecTest {

    // Every time differs, so a swapped pair of fields cannot round-trip
    private static final DatedSleepSchedule SAVED = new DatedSleepSchedule(12L, DaySleepSchedule.builder()
            .nominalWake(TimeOfDay.AT_05_30)
            .nominalBedtime(TimeOfDay.AT_17_00)
            .nominalNextWake(TimeOfDay.AT_04_00)
            .wakeSleepOffset(GameTicks.of(-250))
            .build());

    @Test
    void stateCodec_roundTripsASchedule() {
        // Act
        DataResult<DatedSleepSchedule> decoded = decode(encode(SAVED));

        // Assert
        assertEquals(SAVED, decoded.getOrThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"calendar_day", "nominal_wake", "nominal_bedtime", "nominal_next_wake", "wake_sleep_offset"})
    void stateCodec_failsToRead_aScheduleMissingAField(String field) {
        // Arrange — no value is guessed, since a guessed time would move the villager's bedtime
        CompoundTag stored = encode(SAVED);
        stored.remove(field);

        // Act
        DataResult<DatedSleepSchedule> decoded = decode(stored);

        // Assert
        assertTrue(decoded.isError());
    }

    @Test
    void stateCodec_failsToRead_anUnknownTimeOfDay() {
        // Arrange
        CompoundTag stored = encode(SAVED);
        stored.putString("nominal_bedtime", "AT_17_15");

        // Act
        DataResult<DatedSleepSchedule> decoded = decode(stored);

        // Assert
        assertTrue(decoded.isError());
    }

    private static CompoundTag encode(DatedSleepSchedule schedule) {
        return (CompoundTag) VillagerSleepScheduleAttachmentCodec.STATE_CODEC.encodeStart(NbtOps.INSTANCE, schedule)
                .getOrThrow(message -> new AssertionError("Expected the schedule to encode: " + message));
    }

    private static DataResult<DatedSleepSchedule> decode(Tag stored) {
        return VillagerSleepScheduleAttachmentCodec.STATE_CODEC.parse(NbtOps.INSTANCE, stored);
    }

}
