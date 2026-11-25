package dev.breezes.settlements.domain.time;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClockTicksRangeTest {

    private static final ClockTicks SHORTEST = ClockTicks.of(100);
    private static final ClockTicks LONGEST = ClockTicks.of(103);
    private static final double HIGHEST_FRACTION = Math.nextDown(1.0);

    @Test
    void lengthAtFraction_forAFixedLength_isThatLengthWhateverTheFraction() {
        // Arrange
        ClockTicksRange range = ClockTicksRange.of(SHORTEST);

        // Act and Assert
        assertEquals(SHORTEST, range.lengthAtFraction(0.0));
        assertEquals(SHORTEST, range.lengthAtFraction(0.5));
        assertEquals(SHORTEST, range.lengthAtFraction(HIGHEST_FRACTION));
    }

    @Test
    void lengthAtFraction_forARange_picksEachLengthForAnEqualShareOfFractions() {
        // Arrange
        ClockTicksRange range = ClockTicksRange.between(SHORTEST, LONGEST);
        int lengthCount = (int) (LONGEST.getTicks() - SHORTEST.getTicks() + 1);

        for (int index = 0; index < lengthCount; index++) {
            ClockTicks expected = ClockTicks.of(SHORTEST.getTicks() + index);
            double shareStart = (double) index / lengthCount;
            double shareEnd = Math.nextDown((double) (index + 1) / lengthCount);

            // Act and Assert
            assertEquals(expected, range.lengthAtFraction(shareStart), "Start of share " + index);
            assertEquals(expected, range.lengthAtFraction(shareEnd), "End of share " + index);
        }
    }

    @Test
    void lengthAtFraction_whenTheFractionIsOutsideZeroToBelowOne_isRejected() {
        // Arrange
        ClockTicksRange range = ClockTicksRange.between(SHORTEST, LONGEST);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> range.lengthAtFraction(1.0));
        assertThrows(IllegalArgumentException.class, () -> range.lengthAtFraction(-0.1));
    }

    @Test
    void between_whenTheLongestIsShorterThanTheShortest_isRejected() {
        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> ClockTicksRange.between(LONGEST, SHORTEST));
    }

}
