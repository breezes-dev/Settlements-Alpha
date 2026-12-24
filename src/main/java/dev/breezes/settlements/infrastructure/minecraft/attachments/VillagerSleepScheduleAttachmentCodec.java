package dev.breezes.settlements.infrastructure.minecraft.attachments;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.breezes.settlements.domain.ai.planning.DatedSleepSchedule;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerSleepScheduleAttachmentCodec {

    private static final Codec<TimeOfDay> TIME_OF_DAY_CODEC =
            Codec.STRING.comapFlatMap(VillagerSleepScheduleAttachmentCodec::parseTimeOfDay, Enum::name);

    private static final Codec<GameTicks> GAME_TICKS_CODEC = Codec.INT.xmap(GameTicks::of, GameTicks::getTicksAsInt);

    /**
     * A villager's sleep schedule and its day. Every field is required: a schedule missing one is unreadable, never read
     * with a guessed value.
     */
    public static final Codec<DatedSleepSchedule> STATE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("calendar_day").forGetter(DatedSleepSchedule::calendarDay),
            TIME_OF_DAY_CODEC.fieldOf("nominal_wake").forGetter(dated -> dated.sleepSchedule().nominalWake()),
            TIME_OF_DAY_CODEC.fieldOf("nominal_bedtime").forGetter(dated -> dated.sleepSchedule().nominalBedtime()),
            TIME_OF_DAY_CODEC.fieldOf("nominal_next_wake").forGetter(dated -> dated.sleepSchedule().nominalNextWake()),
            GAME_TICKS_CODEC.fieldOf("wake_sleep_offset").forGetter(dated -> dated.sleepSchedule().wakeSleepOffset())
    ).apply(instance, (calendarDay, nominalWake, nominalBedtime, nominalNextWake, wakeSleepOffset) ->
            new DatedSleepSchedule(calendarDay, DaySleepSchedule.builder()
                    .nominalWake(nominalWake)
                    .nominalBedtime(nominalBedtime)
                    .nominalNextWake(nominalNextWake)
                    .wakeSleepOffset(wakeSleepOffset)
                    .build())));

    private static DataResult<TimeOfDay> parseTimeOfDay(String name) {
        try {
            return DataResult.success(TimeOfDay.valueOf(name));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(() -> "Unknown time of day '" + name + "'");
        }
    }

}
