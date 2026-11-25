package dev.breezes.settlements.domain.time;

import dev.breezes.settlements.shared.util.RandomUtil;

import javax.annotation.Nonnull;
import java.util.Random;

/**
 * A timer whose length is a whole number of ticks drawn from a range, and drawn again on every reset.
 * <p>
 * Elapsed time counts from 0 after each draw, and the timer completes once elapsed time reaches the drawn length.
 */
public class RandomRangeTickable implements ITickable {

    private final ClockTicksRange range;
    private final Random random;

    private long lengthTicks;
    private double elapsedTicks;

    private RandomRangeTickable(@Nonnull ClockTicksRange range, @Nonnull Random random) {
        this.range = range;
        this.random = random;
        this.reset();
    }

    /**
     * Builds a timer drawing its lengths from the shared random source.
     */
    public static RandomRangeTickable of(@Nonnull ClockTicksRange range) {
        return of(range, RandomUtil.RANDOM);
    }

    /**
     * Builds a timer drawing its lengths from the given random source.
     */
    public static RandomRangeTickable of(@Nonnull ClockTicksRange range, @Nonnull Random random) {
        return new RandomRangeTickable(range, random);
    }

    /**
     * Draws a new length from the range and restarts elapsed time at 0.
     */
    @Override
    public void reset() {
        this.lengthTicks = this.range.lengthAtFraction(this.random.nextDouble()).getTicks();
        this.elapsedTicks = 0;
    }

    @Override
    public void tick(double delta) {
        this.elapsedTicks += delta;
    }

    @Override
    public double getTicksElapsed() {
        return this.elapsedTicks;
    }

    @Override
    public long getTicksElapsedRounded() {
        return Math.round(this.elapsedTicks);
    }

    @Override
    public long getTicksRemainingRounded() {
        return Math.round(Math.max(this.lengthTicks - this.elapsedTicks, 0));
    }

    @Override
    public boolean isComplete() {
        return this.elapsedTicks >= this.lengthTicks;
    }

    @Override
    public void forceComplete() {
        this.elapsedTicks = this.lengthTicks;
    }

    @Override
    public String getRemainingCooldownsAsPrettyString() {
        long totalSeconds = this.getTicksRemainingRounded() / ClockTicks.TICKS_PER_SECOND;
        long minutes = totalSeconds / ClockTicks.SECONDS_PER_MINUTE;
        long seconds = totalSeconds % ClockTicks.SECONDS_PER_MINUTE;
        return String.format("%02d:%02d", minutes, seconds);
    }

}
