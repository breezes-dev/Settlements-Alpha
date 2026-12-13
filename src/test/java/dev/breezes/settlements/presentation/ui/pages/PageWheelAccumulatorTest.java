package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PageWheelAccumulatorTest {

    @Test
    void wholeNotchesAfterAdding_returnsTheNotches_ofAWholeMovement() {
        PageWheelAccumulator accumulator = new PageWheelAccumulator();

        assertEquals(1, accumulator.wholeNotchesAfterAdding(1.0));
        assertEquals(-2, accumulator.wholeNotchesAfterAdding(-2.0));
    }

    @Test
    void wholeNotchesAfterAdding_carriesFractionsUntilTheyAddUpToANotch() {
        PageWheelAccumulator accumulator = new PageWheelAccumulator();

        assertEquals(0, accumulator.wholeNotchesAfterAdding(0.4));
        assertEquals(0, accumulator.wholeNotchesAfterAdding(0.4));
        assertEquals(1, accumulator.wholeNotchesAfterAdding(0.4));
        // The 0.2 left over carries on
        assertEquals(1, accumulator.wholeNotchesAfterAdding(0.8));
    }

    @Test
    void wholeNotchesAfterAdding_carriesNegativeFractionsToo() {
        PageWheelAccumulator accumulator = new PageWheelAccumulator();

        assertEquals(0, accumulator.wholeNotchesAfterAdding(-0.6));
        assertEquals(-1, accumulator.wholeNotchesAfterAdding(-0.6));
    }

    @Test
    void wholeNotchesAfterAdding_countsAMovementJustShortOfANotch_asRoundingError() {
        PageWheelAccumulator accumulator = new PageWheelAccumulator();
        double tenthsOfANotch = 0.1;

        int notches = 0;
        for (int step = 0; step < 10; step++) {
            notches += accumulator.wholeNotchesAfterAdding(tenthsOfANotch);
        }

        // Ten additions of 0.1 sum to just under 1.0 in floating point
        assertEquals(1, notches);
    }

    @Test
    void wholeNotchesAfterAdding_cancelsOppositeMovements_beforeTheyCountAsANotch() {
        PageWheelAccumulator accumulator = new PageWheelAccumulator();

        assertEquals(0, accumulator.wholeNotchesAfterAdding(0.7));
        assertEquals(0, accumulator.wholeNotchesAfterAdding(-0.7));
        assertEquals(0, accumulator.wholeNotchesAfterAdding(0.7));
    }

}
