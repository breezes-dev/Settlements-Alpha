package dev.breezes.settlements.domain.time;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CivilTimeOfDayTest {

    private static final CivilTimeOfDay MORNING = CivilTimeOfDay.of(TimeOfDay.AT_08_00);
    private static final CivilTimeOfDay EVENING = CivilTimeOfDay.of(TimeOfDay.AT_20_00);

    @Test
    void acceptsTheFirstAndLastTickOfTheDay() {
        // Act, Assert
        assertDoesNotThrow(() -> new CivilTimeOfDay(0));
        assertDoesNotThrow(() -> new CivilTimeOfDay(TimeOfDay.TICKS_PER_DAY - 1));
    }

    @Test
    void rejectsATickOutsideTheDay() {
        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new CivilTimeOfDay(-1));
        assertThrows(IllegalArgumentException.class, () -> new CivilTimeOfDay(TimeOfDay.TICKS_PER_DAY));
    }

    @Test
    void of_ordersHalfHoursAcrossDawnInCivilOrder() {
        // Arrange
        CivilTimeOfDay beforeDawn = CivilTimeOfDay.of(TimeOfDay.AT_05_30);
        CivilTimeOfDay dawn = CivilTimeOfDay.of(TimeOfDay.AT_06_00);

        // Act
        boolean dawnIsAfterBeforeDawn = dawn.isAfter(beforeDawn);
        boolean beforeDawnIsAfterDawn = beforeDawn.isAfter(dawn);

        // Assert
        assertTrue(dawnIsAfterBeforeDawn);
        assertFalse(beforeDawnIsAfterDawn);
    }

    @Test
    void isAfter_returnsFalseForAnEqualTime() {
        // Arrange
        CivilTimeOfDay equalMorning = CivilTimeOfDay.of(TimeOfDay.AT_08_00);

        // Act
        boolean isAfter = MORNING.isAfter(equalMorning);

        // Assert
        assertFalse(isAfter);
    }

    @Test
    void plusClamped_addsAnOffsetThatStaysInsideTheRange() {
        // Arrange
        CivilTimeOfDay noon = CivilTimeOfDay.of(TimeOfDay.AT_12_00);
        GameTicks earlier = GameTicks.hours(-1);
        GameTicks later = GameTicks.hours(1);

        // Act
        CivilTimeOfDay movedEarlier = noon.plusClamped(earlier, MORNING, EVENING);
        CivilTimeOfDay movedLater = noon.plusClamped(later, MORNING, EVENING);

        // Assert
        assertEquals(CivilTimeOfDay.of(TimeOfDay.AT_11_00), movedEarlier);
        assertEquals(CivilTimeOfDay.of(TimeOfDay.AT_13_00), movedLater);
    }

    @Test
    void plusClamped_clampsToTheRangeEnds() {
        // Arrange
        GameTicks pastEitherEnd = GameTicks.days(1);
        CivilTimeOfDay noon = CivilTimeOfDay.of(TimeOfDay.AT_12_00);

        // Act
        CivilTimeOfDay clampedEarly = noon.plusClamped(GameTicks.of(-pastEitherEnd.getTicksAsInt()), MORNING, EVENING);
        CivilTimeOfDay clampedLate = noon.plusClamped(pastEitherEnd, MORNING, EVENING);

        // Assert
        assertEquals(MORNING, clampedEarly);
        assertEquals(EVENING, clampedLate);
    }

    @Test
    void plusClamped_clampsOffsetsAtTheIntLimitsWithoutWrapping() {
        // Arrange
        CivilTimeOfDay noon = CivilTimeOfDay.of(TimeOfDay.AT_12_00);

        // Act
        CivilTimeOfDay mostNegative = noon.plusClamped(GameTicks.of(Integer.MIN_VALUE), MORNING, EVENING);
        CivilTimeOfDay mostPositive = noon.plusClamped(GameTicks.of(Integer.MAX_VALUE), MORNING, EVENING);

        // Assert
        assertEquals(MORNING, mostNegative);
        assertEquals(EVENING, mostPositive);
    }

    @Test
    void plusClamped_rejectsARangeWhoseEarliestIsAfterItsLatest() {
        // Arrange
        CivilTimeOfDay noon = CivilTimeOfDay.of(TimeOfDay.AT_12_00);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> noon.plusClamped(GameTicks.of(0), EVENING, MORNING));
    }

}
