package dev.breezes.settlements.domain.time;

import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * An exact time of day on the midnight-anchored civil clock, with no calendar day.
 *
 * @param civilTick ticks since midnight, at least 0 and less than TimeOfDay.TICKS_PER_DAY
 */
public record CivilTimeOfDay(int civilTick) {

    public CivilTimeOfDay {
        Validate.isTrue(TimeOfDay.isValidTick(civilTick),
                "Civil time of day must be at least 0 and less than %d ticks, not %d",
                TimeOfDay.TICKS_PER_DAY, civilTick);
    }

    /**
     * Returns the civil time of a half-hour time of day.
     */
    public static CivilTimeOfDay of(@Nonnull TimeOfDay timeOfDay) {
        return new CivilTimeOfDay(timeOfDay.getCivilTick());
    }

    /**
     * Returns whether this time is strictly later than the other, with midnight first in civil order.
     */
    public boolean isAfter(@Nonnull CivilTimeOfDay other) {
        return this.civilTick > other.civilTick;
    }

    /**
     * Returns this time moved by a signed offset, clamped to the range from earliest to latest inclusive.
     * Offsets of any size are accepted.
     *
     * @throws IllegalArgumentException if earliest is after latest
     */
    public CivilTimeOfDay plusClamped(@Nonnull GameTicks offset,
                                      @Nonnull CivilTimeOfDay earliest,
                                      @Nonnull CivilTimeOfDay latest) {
        Validate.isTrue(!earliest.isAfter(latest), "Clamp range earliest %s must not be after latest %s", earliest, latest);
        // Widening to long keeps an offset near the int limits from wrapping before the clamp.
        long shiftedTick = (long) this.civilTick + offset.getTicksAsInt();
        return new CivilTimeOfDay(Math.clamp(shiftedTick, earliest.civilTick, latest.civilTick));
    }

}
