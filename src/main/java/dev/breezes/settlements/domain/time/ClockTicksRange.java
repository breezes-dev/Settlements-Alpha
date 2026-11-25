package dev.breezes.settlements.domain.time;

import org.apache.commons.lang3.Validate;

/**
 * A duration that may be any whole number of ticks from the shortest to the longest inclusive. A range whose ends are
 * equal is one fixed length.
 *
 * @param shortest the shortest length
 * @param longest  the longest length; not shorter than the shortest
 */
public record ClockTicksRange(ClockTicks shortest, ClockTicks longest) {

    public ClockTicksRange {
        Validate.notNull(shortest, "Clock ticks range shortest length must not be null");
        Validate.notNull(longest, "Clock ticks range longest length must not be null");
        Validate.isTrue(shortest.getTicks() <= longest.getTicks(),
                "Clock ticks range longest length (%s) must not be shorter than the shortest (%s)", longest, shortest);
    }

    /**
     * Returns a range of exactly the given length.
     */
    public static ClockTicksRange of(ClockTicks length) {
        return new ClockTicksRange(length, length);
    }

    /**
     * Returns a range from shortest to longest inclusive.
     */
    public static ClockTicksRange between(ClockTicks shortest, ClockTicks longest) {
        return new ClockTicksRange(shortest, longest);
    }

    /**
     * Returns the length the given fraction picks. A fraction of 0 picks the shortest length and the greatest fraction
     * below 1 picks the longest. Each length in the range is picked by an equal share of [0, 1), so a uniform fraction
     * picks each length with equal chance.
     *
     * @param fraction a value in [0, 1)
     * @throws IllegalArgumentException if the fraction is outside [0, 1)
     */
    public ClockTicks lengthAtFraction(double fraction) {
        long ticks = this.ticksAtFraction(fraction);
        return ticks == this.shortest.getTicks() ? this.shortest : ClockTicks.of(ticks);
    }

    /**
     * Returns the picked length in simulation ticks without allocating a duration. Accepts fractions in [0, 1).
     */
    public long ticksAtFraction(double fraction) {
        if (!(fraction >= 0.0 && fraction < 1.0)) {
            throw new IllegalArgumentException("Clock ticks range fraction must be in [0, 1) but was " + fraction);
        }

        long shortestTicks = this.shortest.getTicks();
        long span = this.longest.getTicks() - shortestTicks;

        // The clamp keeps a fraction just below 1 from rounding up past the longest length
        return shortestTicks + Math.min(span, (long) (fraction * (span + 1)));
    }

}
