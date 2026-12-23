package dev.breezes.settlements.domain.animal.golem;

import dev.breezes.settlements.domain.time.ClockTicks;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The rules for how hot a tuffie is. Heat is the game time the tuffie stays hot until, and the heat left is how far
 * that time is ahead of the game time, out of the span a full heat lasts. The tuffie cools as the game time catches
 * up, and each tick in a source pushes the time ahead faster than the game time passes.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TuffieHeat {

    private static final ClockTicks FULL_HEAT_COOL_DOWN = ClockTicks.minutes(5);
    private static final ClockTicks COLD_TO_FULL_HEAT_UP = ClockTicks.seconds(30);

    /**
     * Returns the game time a tuffie stays hot until after one more tick in a source, at the given game time. Each
     * tick in a source adds the same heat, until the heat is full.
     */
    public static long hotUntilAfterTickInSource(long hotUntil, long gameTime) {
        long fullHeatTicks = FULL_HEAT_COOL_DOWN.getTicks();
        // The extra tick makes up for the tick of cooling that each step of the game time takes
        long ticksGained = fullHeatTicks / COLD_TO_FULL_HEAT_UP.getTicks() + 1;
        return Math.min(gameTime + fullHeatTicks, Math.max(hotUntil, gameTime) + ticksGained);
    }

    /**
     * Returns whether the tuffie is hot at the given game time.
     */
    public static boolean isHot(long hotUntil, long gameTime) {
        return gameTime < hotUntil;
    }

    /**
     * Returns whether a synced copy of the hot-until time should be sent again. Out of a source it always matches the
     * exact time. In a source it follows in steps of 1% of full heat, so heating up, or holding full heat, doesn't sync
     * every tick.
     */
    public static boolean needsSync(long syncedHotUntil, long hotUntil, boolean inHeatSource) {
        if (syncedHotUntil == hotUntil) {
            return false;
        }

        return !inHeatSource || Math.abs(hotUntil - syncedHotUntil) >= FULL_HEAT_COOL_DOWN.getTicks() / 100;
    }

    /**
     * Returns how much heat the tuffie has left, from 0 when cold to 1 at full heat.
     *
     * @param gameTimeWithPartialTick the game time plus the fraction of the current tick that has passed
     */
    public static float heatLeft(long hotUntil, double gameTimeWithPartialTick) {
        double fraction = (hotUntil - gameTimeWithPartialTick) / FULL_HEAT_COOL_DOWN.getTicks();
        return (float) Math.max(0.0D, Math.min(1.0D, fraction));
    }

}
