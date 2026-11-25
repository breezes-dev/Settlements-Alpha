package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DaySleepScheduleTest {

    private static final int QUARTER_HOUR_TICKS = GameTicks.TICKS_PER_GAME_HOUR / 4;
    private static final int EARLY_BIRD_OFFSET_TICKS = -QUARTER_HOUR_TICKS;
    private static final int NIGHT_OWL_OFFSET_TICKS = QUARTER_HOUR_TICKS;

    private static final CivilTimeOfDay MIDNIGHT = CivilTimeOfDay.of(TimeOfDay.AT_00_00);
    private static final CivilTimeOfDay LATEST_WAKE = CivilTimeOfDay.of(DaySleepSchedule.LATEST_WAKE);
    private static final CivilTimeOfDay LATEST_BEDTIME = CivilTimeOfDay.of(DaySleepSchedule.LATEST_BEDTIME);

    @Test
    void rejectsNominalBedtimeEqualToNominalWake() {
        // Arrange
        DaySleepSchedule.DaySleepScheduleBuilder builder = scheduleBuilder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_07_00);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsNominalBedtimeBeforeNominalWake() {
        // Arrange
        DaySleepSchedule.DaySleepScheduleBuilder builder = scheduleBuilder()
                .nominalWake(TimeOfDay.AT_22_00)
                .nominalBedtime(TimeOfDay.AT_19_00);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void acceptsNominalBedtimeAfterAPreDawnNominalWake() {
        // Arrange
        DaySleepSchedule.DaySleepScheduleBuilder builder = scheduleBuilder()
                .nominalWake(TimeOfDay.AT_04_00)
                .nominalBedtime(TimeOfDay.AT_21_00);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void acceptsNominalNextWakeAtTheLatestWake() {
        // Arrange
        DaySleepSchedule.DaySleepScheduleBuilder builder =
                scheduleBuilder().nominalNextWake(DaySleepSchedule.LATEST_WAKE);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void rejectsNominalNextWakeHalfAnHourAfterTheLatestWake() {
        // Arrange
        TimeOfDay halfHourAfterLatestWake = TimeOfDay.values()[DaySleepSchedule.LATEST_WAKE.ordinal() + 1];
        DaySleepSchedule.DaySleepScheduleBuilder builder = scheduleBuilder().nominalNextWake(halfHourAfterLatestWake);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void acceptsNominalNextWakeEarlierThanThisDaysNominalBedtime() {
        // Arrange
        DaySleepSchedule.DaySleepScheduleBuilder builder = scheduleBuilder()
                .nominalBedtime(TimeOfDay.AT_22_00)
                .nominalNextWake(TimeOfDay.AT_04_00);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void rejectsAnOmittedOffset() {
        // Arrange
        DaySleepSchedule.DaySleepScheduleBuilder builder = DaySleepSchedule.builder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(TimeOfDay.AT_07_00);

        // Act, Assert
        assertThrows(NullPointerException.class, builder::build);
    }

    @Test
    void exactTimesAddAnEarlyBirdOffset_whenNoCapIntervenes() {
        // Arrange
        DaySleepSchedule schedule = scheduleBuilder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(TimeOfDay.AT_06_00)
                .wakeSleepOffset(GameTicks.of(EARLY_BIRD_OFFSET_TICKS))
                .build();

        // Act
        CivilTimeOfDay wake = schedule.wake();
        CivilTimeOfDay bedtime = schedule.bedtime();
        CivilTimeOfDay nextWake = schedule.nextWake();

        // Assert
        assertEquals(new CivilTimeOfDay(TimeOfDay.AT_07_00.getCivilTick() + EARLY_BIRD_OFFSET_TICKS), wake);
        assertEquals(new CivilTimeOfDay(TimeOfDay.AT_21_00.getCivilTick() + EARLY_BIRD_OFFSET_TICKS), bedtime);
        assertEquals(new CivilTimeOfDay(TimeOfDay.AT_06_00.getCivilTick() + EARLY_BIRD_OFFSET_TICKS), nextWake);
    }

    @Test
    void exactTimesAddANightOwlOffset_whenNoCapIntervenes() {
        // Arrange
        DaySleepSchedule schedule = scheduleBuilder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(TimeOfDay.AT_06_00)
                .wakeSleepOffset(GameTicks.of(NIGHT_OWL_OFFSET_TICKS))
                .build();

        // Act
        CivilTimeOfDay wake = schedule.wake();
        CivilTimeOfDay bedtime = schedule.bedtime();
        CivilTimeOfDay nextWake = schedule.nextWake();

        // Assert
        assertEquals(new CivilTimeOfDay(TimeOfDay.AT_07_00.getCivilTick() + NIGHT_OWL_OFFSET_TICKS), wake);
        assertEquals(new CivilTimeOfDay(TimeOfDay.AT_21_00.getCivilTick() + NIGHT_OWL_OFFSET_TICKS), bedtime);
        assertEquals(new CivilTimeOfDay(TimeOfDay.AT_06_00.getCivilTick() + NIGHT_OWL_OFFSET_TICKS), nextWake);
    }

    @Test
    void wakeClampsAtMidnight_forAnEarlyBirdWithAMidnightNominalWake() {
        // Arrange
        DaySleepSchedule schedule = scheduleBuilder()
                .nominalWake(TimeOfDay.AT_00_00)
                .nominalNextWake(TimeOfDay.AT_00_00)
                .wakeSleepOffset(GameTicks.of(EARLY_BIRD_OFFSET_TICKS))
                .build();

        // Act
        CivilTimeOfDay wake = schedule.wake();
        CivilTimeOfDay nextWake = schedule.nextWake();

        // Assert
        assertEquals(MIDNIGHT, wake);
        assertEquals(MIDNIGHT, nextWake);
    }

    @Test
    void bedtimeStaysAfterWake_whenAnEarlyBirdsNominalDayIsTheFirstHalfHour() {
        // Arrange
        DaySleepSchedule schedule = scheduleBuilder()
                .nominalWake(TimeOfDay.AT_00_00)
                .nominalBedtime(TimeOfDay.AT_00_30)
                .wakeSleepOffset(GameTicks.of(-TimeOfDay.TICKS_PER_DAY))
                .build();

        // Act
        CivilTimeOfDay wake = schedule.wake();
        CivilTimeOfDay bedtime = schedule.bedtime();

        // Assert
        assertTrue(bedtime.isAfter(wake));
    }

    @Test
    void bedtimeClampsAtTheLatestBedtime_forANightOwl() {
        // Arrange
        DaySleepSchedule schedule = scheduleBuilder()
                .nominalBedtime(DaySleepSchedule.LATEST_BEDTIME)
                .wakeSleepOffset(GameTicks.of(NIGHT_OWL_OFFSET_TICKS))
                .build();

        // Act
        CivilTimeOfDay bedtime = schedule.bedtime();

        // Assert
        assertEquals(LATEST_BEDTIME, bedtime);
    }

    @Test
    void wakeClampsAtTheLatestWake_forANightOwlWakingAtTheLatestWake() {
        // Arrange
        DaySleepSchedule schedule = scheduleBuilder()
                .nominalWake(DaySleepSchedule.LATEST_WAKE)
                .nominalBedtime(DaySleepSchedule.LATEST_BEDTIME)
                .nominalNextWake(DaySleepSchedule.LATEST_WAKE)
                .wakeSleepOffset(GameTicks.of(NIGHT_OWL_OFFSET_TICKS))
                .build();

        // Act
        CivilTimeOfDay wake = schedule.wake();
        CivilTimeOfDay bedtime = schedule.bedtime();
        CivilTimeOfDay nextWake = schedule.nextWake();

        // Assert
        assertEquals(LATEST_WAKE, wake);
        assertTrue(bedtime.isAfter(wake));
        assertEquals(LATEST_WAKE, nextWake);
    }

    @Test
    void exactTimesKeepTheirBounds_forOffsetsOfAnySizeAndSign() {
        // Arrange
        List<Integer> offsets = List.of(Integer.MIN_VALUE, -TimeOfDay.TICKS_PER_DAY, EARLY_BIRD_OFFSET_TICKS, 0,
                NIGHT_OWL_OFFSET_TICKS, TimeOfDay.TICKS_PER_DAY, Integer.MAX_VALUE);
        List<DaySleepSchedule.DaySleepScheduleBuilder> extremeDays = List.of(
                scheduleBuilder().nominalWake(TimeOfDay.AT_00_00).nominalBedtime(TimeOfDay.AT_00_30)
                        .nominalNextWake(TimeOfDay.AT_00_00),
                scheduleBuilder().nominalWake(DaySleepSchedule.LATEST_WAKE)
                        .nominalBedtime(DaySleepSchedule.LATEST_BEDTIME).nominalNextWake(DaySleepSchedule.LATEST_WAKE));

        for (DaySleepSchedule.DaySleepScheduleBuilder extremeDay : extremeDays) {
            for (int offset : offsets) {
                DaySleepSchedule schedule = extremeDay.wakeSleepOffset(GameTicks.of(offset)).build();

                // Act
                CivilTimeOfDay wake = schedule.wake();
                CivilTimeOfDay bedtime = schedule.bedtime();
                CivilTimeOfDay nextWake = schedule.nextWake();

                // Assert
                String context = schedule.toString();
                assertFalse(wake.isAfter(LATEST_WAKE), context);
                assertTrue(bedtime.isAfter(wake), context);
                assertFalse(bedtime.isAfter(LATEST_BEDTIME), context);
                assertFalse(nextWake.isAfter(LATEST_WAKE), context);
            }
        }
    }

    @Test
    void wakeEqualsThePreviousDaysNextWake_whenPlannedAgainstItWithTheSameOffset() {
        // Arrange
        List<TimeOfDay> nominalWakes = List.of(TimeOfDay.AT_00_00, TimeOfDay.AT_05_00, DaySleepSchedule.LATEST_WAKE);
        List<Integer> offsets = List.of(EARLY_BIRD_OFFSET_TICKS, NIGHT_OWL_OFFSET_TICKS);

        for (TimeOfDay nominalWake : nominalWakes) {
            for (int offset : offsets) {
                DaySleepSchedule previousDay = scheduleBuilder()
                        .nominalNextWake(nominalWake)
                        .wakeSleepOffset(GameTicks.of(offset))
                        .build();
                DaySleepSchedule followingDay = scheduleBuilder()
                        .nominalWake(nominalWake)
                        .nominalBedtime(DaySleepSchedule.LATEST_BEDTIME)
                        .wakeSleepOffset(GameTicks.of(offset))
                        .build();

                // Act
                CivilTimeOfDay committedWake = previousDay.nextWake();
                CivilTimeOfDay keptWake = followingDay.wake();

                // Assert
                assertEquals(committedWake, keptWake, nominalWake + " with offset " + offset);
            }
        }
    }

    @Test
    void validNominalBedtimeAfter_keepsAPreferredBedtimeAfterTheWake() {
        // Arrange
        TimeOfDay wake = TimeOfDay.AT_07_00;
        TimeOfDay preferred = TimeOfDay.AT_19_00;

        // Act
        TimeOfDay bedtime = DaySleepSchedule.validNominalBedtimeAfter(wake, preferred);

        // Assert
        assertEquals(preferred, bedtime);
    }

    @Test
    void validNominalBedtimeAfter_returnsTheLatestBedtime_whenThePreferredEqualsTheWake() {
        // Arrange
        TimeOfDay wake = TimeOfDay.AT_19_00;

        // Act
        TimeOfDay bedtime = DaySleepSchedule.validNominalBedtimeAfter(wake, wake);

        // Assert
        assertEquals(DaySleepSchedule.LATEST_BEDTIME, bedtime);
    }

    @Test
    void validNominalBedtimeAfter_returnsAValidBedtime_whenAnAuthoredWakeFollowsTheBaselineBedtime() {
        // Arrange
        TimeOfDay authoredWake = TimeOfDay.AT_22_00;
        TimeOfDay baselineBedtime = TimeOfDay.AT_19_00;

        // Act
        TimeOfDay bedtime = DaySleepSchedule.validNominalBedtimeAfter(authoredWake, baselineBedtime);

        // Assert
        assertDoesNotThrow(() -> scheduleBuilder().nominalWake(authoredWake).nominalBedtime(bedtime).build());
    }

    @Test
    void validNominalBedtimeAfter_stillYieldsAValidBedtime_whenTheWakeIsTheLatestWake() {
        // Arrange
        TimeOfDay wake = DaySleepSchedule.LATEST_WAKE;

        // Act
        TimeOfDay bedtime = DaySleepSchedule.validNominalBedtimeAfter(wake, TimeOfDay.AT_07_00);

        // Assert
        assertDoesNotThrow(() -> scheduleBuilder().nominalWake(wake).nominalBedtime(bedtime).build());
    }

    @Test
    void validNominalBedtimeAfter_rejectsAWakeAfterTheLatestWake() {
        // Arrange
        TimeOfDay wakeAfterLatest = TimeOfDay.values()[DaySleepSchedule.LATEST_WAKE.ordinal() + 1];

        // Act, Assert
        assertThrows(IllegalArgumentException.class,
                () -> DaySleepSchedule.validNominalBedtimeAfter(wakeAfterLatest, TimeOfDay.AT_23_30));
    }

    private static DaySleepSchedule.DaySleepScheduleBuilder scheduleBuilder() {
        return DaySleepSchedule.builder()
                .nominalWake(TimeOfDay.AT_07_00)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(TimeOfDay.AT_07_00)
                .wakeSleepOffset(GameTicks.of(0));
    }

}
