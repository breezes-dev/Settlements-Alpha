package dev.breezes.settlements.domain.time;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RandomRangeTickableTest {

    private static final long SEED = 20261108L;
    private static final ClockTicksRange WIDE_RANGE = ClockTicksRange.between(ClockTicks.of(40), ClockTicks.of(400));
    private static final int DRAW_COUNT = 12;

    @Test
    void elapsed_isZeroRightAfterConstruction() {
        // Arrange and Act
        RandomRangeTickable tickable = RandomRangeTickable.of(WIDE_RANGE, new Random(SEED));

        // Assert
        assertEquals(0, tickable.getTicksElapsed());
        assertFalse(tickable.isComplete());
    }

    @Test
    void elapsed_isZeroRightAfterReset() {
        // Arrange
        RandomRangeTickable tickable = RandomRangeTickable.of(WIDE_RANGE, new Random(SEED));
        tickable.tick(7);

        // Act
        tickable.reset();

        // Assert
        assertEquals(0, tickable.getTicksElapsed());
        assertFalse(tickable.isComplete());
    }

    @Test
    void tickedByOne_completesExactlyAtTheDrawnLengthWithinTheRange() {
        // Arrange
        ClockTicks expectedLength = WIDE_RANGE.lengthAtFraction(new Random(SEED).nextDouble());
        RandomRangeTickable tickable = RandomRangeTickable.of(WIDE_RANGE, new Random(SEED));

        // Act
        long ticksUntilComplete = 0;
        while (!tickable.isComplete()) {
            tickable.tick(1);
            ticksUntilComplete++;
        }

        // Assert
        assertEquals(expectedLength.getTicks(), ticksUntilComplete);
        assertTrue(ticksUntilComplete >= WIDE_RANGE.shortest().getTicks());
        assertTrue(ticksUntilComplete <= WIDE_RANGE.longest().getTicks());
    }

    @Test
    void tickedByOne_completesExactlyAtTheFixedLengthOfAFixedRange() {
        // Arrange
        ClockTicks fixedLength = ClockTicks.of(25);
        RandomRangeTickable tickable = RandomRangeTickable.of(ClockTicksRange.of(fixedLength), new Random(SEED));

        // Act
        for (long tick = 1; tick < fixedLength.getTicks(); tick++) {
            tickable.tick(1);

            // Assert
            assertFalse(tickable.isComplete(), "Complete early at tick " + tick);
        }
        tickable.tick(1);
        assertTrue(tickable.isComplete());
    }

    @Test
    void reset_redrawsTheLength() {
        // Arrange
        RandomRangeTickable tickable = RandomRangeTickable.of(WIDE_RANGE, new Random(SEED));
        Set<Long> lengths = new HashSet<>();

        // Act
        for (int draw = 0; draw < DRAW_COUNT; draw++) {
            long ticksUntilComplete = 0;
            while (!tickable.isComplete()) {
                tickable.tick(1);
                ticksUntilComplete++;
            }
            lengths.add(ticksUntilComplete);
            tickable.reset();
        }

        // Assert
        assertTrue(lengths.size() > 1, "Every draw gave the same length");
    }

}
