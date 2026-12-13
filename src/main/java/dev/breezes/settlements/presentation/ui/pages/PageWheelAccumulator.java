package dev.breezes.settlements.presentation.ui.pages;

/**
 * Turns wheel movement into whole notches, carrying any fraction to the next call. Small trackpad movements add up
 * to a notch. Concurrent access requires external synchronization.
 */
public final class PageWheelAccumulator {

    /**
     * The largest shortfall from a whole notch that counts as rounding error, in notches.
     */
    private static final double ROUNDING_TOLERANCE = 1.0E-6;

    /**
     * The signed fractional remainder carried between calls, in notches.
     */
    private double carriedNotches;

    /**
     * Adds the wheel's movement to the carried fraction and takes out its whole notches.
     *
     * @param wheelAmount the wheel's movement in notches
     * @return the signed whole notches taken, in the direction of the movement, or zero when less than one has built up
     */
    public int wholeNotchesAfterAdding(double wheelAmount) {
        this.carriedNotches += wheelAmount;
        // Floating-point rounding can leave the magnitude just short of a whole notch
        int wholeNotches = (int) (this.carriedNotches + Math.copySign(ROUNDING_TOLERANCE, this.carriedNotches));
        this.carriedNotches -= wholeNotches;
        return wholeNotches;
    }

}
