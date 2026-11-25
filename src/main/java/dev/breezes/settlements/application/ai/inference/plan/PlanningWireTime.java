package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Converts between domain times and the time text of the PLAN wire.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PlanningWireTime {

    private static final int MINUTES_PER_HOUR = 60;

    private static final Map<String, TimeOfDay> HALF_HOURS_BY_TEXT = Arrays.stream(TimeOfDay.values())
            .collect(Collectors.toUnmodifiableMap(PlanningWireTime::formatHalfHour, Function.identity()));

    /**
     * Returns the half-hour time as wire text, such as 08:30.
     */
    public static String formatHalfHour(@Nonnull TimeOfDay timeOfDay) {
        return formatCivilTick(timeOfDay.getCivilTick());
    }

    /**
     * Returns the half-hour time the text names, or empty unless the text is exactly one of 00:00 through 23:30 on the
     * hour or half hour.
     */
    public static Optional<TimeOfDay> parseHalfHour(@Nonnull String text) {
        return Optional.ofNullable(HALF_HOURS_BY_TEXT.get(text));
    }

    /**
     * Returns the moment as a planned-day moment: its calendar day minus the planned day, and its civil time truncated
     * to the minute.
     *
     * @throws ArithmeticException if the day offset does not fit in an int
     */
    public static PlannedDayMomentDTO toPlannedDayMoment(@Nonnull CivilDateTime moment, long plannedCalendarDay) {
        long momentCalendarDay = moment.calendarDay();
        int civilTick = WorldCalendar.civilOffsetWithin(momentCalendarDay, moment.dayTime());
        return new PlannedDayMomentDTO(Math.toIntExact(momentCalendarDay - plannedCalendarDay), formatCivilTick(civilTick));
    }

    private static String formatCivilTick(int civilTick) {
        int hour = civilTick / GameTicks.TICKS_PER_GAME_HOUR;
        // Integer division truncates, so a moment never reads later than it happened.
        int minute = civilTick % GameTicks.TICKS_PER_GAME_HOUR * MINUTES_PER_HOUR / GameTicks.TICKS_PER_GAME_HOUR;
        // The root locale keeps the digits ASCII whatever the server's default locale is.
        return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
    }

}
