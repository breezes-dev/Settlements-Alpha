package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.time.GameTicks;

import java.util.Random;
import java.util.UUID;

/**
 * Immutable per-villager timing variation.
 * <p>
 * Offsets are measured in game ticks; negative values shift times earlier, and positive values shift them later.
 */
public final class Chronotype {

    /**
     * Maximum absolute wake and bedtime offset, in game minutes.
     */
    public static final int WAKE_SLEEP_RANGE_MINUTES = 40;

    private static final int WAKE_SLEEP_RANGE = GameTicks.minutes(WAKE_SLEEP_RANGE_MINUTES).getTicksAsInt();

    /**
     * Maximum absolute meal offset, in game ticks. Smaller than the wake and bedtime range to help preserve
     * a shared meal window.
     */
    private static final int MEAL_RANGE = GameTicks.minutes(12).getTicksAsInt();

    private final int wakeSleepOffsetTicks;
    private final int mealOffsetTicks;

    private Chronotype(long seed) {
        // Mix nearby seeds to reduce correlation between villagers' offsets
        // Keep the draw order fixed to preserve the offsets assigned to each seed
        Random rng = new Random(murmur64(seed));
        this.wakeSleepOffsetTicks = (int) Math.round(rng.nextDouble() * 2 * WAKE_SLEEP_RANGE) - WAKE_SLEEP_RANGE;
        this.mealOffsetTicks = (int) Math.round(rng.nextDouble() * 2 * MEAL_RANGE) - MEAL_RANGE;
    }

    /**
     * Returns the 64-bit Murmur3 finalization mix of the input.
     */
    private static long murmur64(long v) {
        v ^= (v >>> 33);
        v *= 0xff51afd7ed558ccdL;
        v ^= (v >>> 33);
        v *= 0xc4ceb9fe1a85ec53L;
        v ^= (v >>> 33);
        return v;
    }

    /**
     * Creates a chronotype with identical offsets for repeated calls with the same villager id.
     */
    public static Chronotype forVillager(UUID villagerId) {
        return new Chronotype(villagerId.getMostSignificantBits() ^ villagerId.getLeastSignificantBits());
    }

    /**
     * Returns the shared wake and bedtime offset in game ticks, from -WAKE_SLEEP_RANGE to WAKE_SLEEP_RANGE, inclusive.
     */
    public int wakeSleepOffsetTicks() {
        return this.wakeSleepOffsetTicks;
    }

    /**
     * Returns the meal timing offset in game ticks, from -MEAL_RANGE to MEAL_RANGE, inclusive.
     */
    public int mealOffsetTicks() {
        return this.mealOffsetTicks;
    }

}
