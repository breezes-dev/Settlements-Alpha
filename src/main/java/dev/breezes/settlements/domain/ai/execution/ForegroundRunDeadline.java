package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The limits on one foreground run, each on its own clock. The ceiling stays fixed from the run's start, and
 * shortening only ever moves the civil cap earlier.
 *
 * @param ceilingGameTime the game time at which the run's elapsed-time ceiling is reached
 * @param civilCap        the civil moment at which the run must stop; null when no civil cap applies
 */
public record ForegroundRunDeadline(long ceilingGameTime, @Nullable CivilDateTime civilCap) {

    /**
     * Returns the deadline of a run that starts at the game time with the elapsed-time ceiling and no civil cap. A
     * ceiling that would pass the largest representable game time ends there instead.
     *
     * @throws IllegalArgumentException if the run ceiling is not positive
     */
    public static ForegroundRunDeadline startingAt(long startGameTime, @Nonnull ClockTicks runCeiling) {
        long runCeilingTicks = runCeiling.getTicks();
        Validate.isTrue(runCeilingTicks > 0, "Foreground run ceiling must be positive, not %d ticks", runCeilingTicks);
        // Saturate so a huge ceiling never wraps around to a game time before the start.
        long ceilingGameTime = startGameTime > Long.MAX_VALUE - runCeilingTicks
                ? Long.MAX_VALUE
                : startGameTime + runCeilingTicks;
        return new ForegroundRunDeadline(ceilingGameTime, null);
    }

    /**
     * Returns a deadline with the same ceiling and the earlier of the present civil cap and the given one. An absent
     * civil cap counts as later than any cap. Each call may allocate.
     */
    public ForegroundRunDeadline withCivilCapNoLaterThan(@Nonnull CivilDateTime cap) {
        if (this.civilCap != null && !cap.isBefore(this.civilCap)) {
            return this;
        }

        return new ForegroundRunDeadline(this.ceilingGameTime, cap);
    }

    /**
     * Returns BLOCK_BOUNDARY_CAP_REACHED or RUN_CEILING_REACHED for the limit the run has reached, or null when it has
     * reached neither. A present civil cap is reached when now is at or past it, and the ceiling when the game time is
     * at or past it. When both are reached, returns BLOCK_BOUNDARY_CAP_REACHED.
     */
    @Nullable
    public ExecutionEndingReason reachedLimitAt(long gameTime, @Nonnull CivilDateTime now) {
        // Check the cap first: it is the planned stop, while the ceiling is only a safety net.
        if (this.civilCap != null && !now.isBefore(this.civilCap)) {
            return ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED;
        }
        if (gameTime >= this.ceilingGameTime) {
            return ExecutionEndingReason.RUN_CEILING_REACHED;
        }

        return null;
    }

}
