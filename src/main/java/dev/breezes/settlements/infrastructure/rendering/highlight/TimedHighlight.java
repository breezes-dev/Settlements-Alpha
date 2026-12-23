package dev.breezes.settlements.infrastructure.rendering.highlight;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.ref.WeakReference;

/**
 * At most one target highlighted for a fixed time. It holds the target weakly, so highlighting something never keeps
 * it, or whatever it refers to, alive.
 */
@ClientSide
final class TimedHighlight<T> {

    private final long durationMillis;

    /**
     * The highlighted target, or null while nothing is highlighted.
     */
    @Nullable
    private WeakReference<T> target;

    private long endsAtMillis;

    TimedHighlight(long durationMillis) {
        this.durationMillis = durationMillis;
    }

    /**
     * Highlights the target for the full duration, in place of any other.
     */
    void start(@Nonnull T target, long nowMillis) {
        this.target = new WeakReference<>(target);
        this.endsAtMillis = nowMillis + this.durationMillis;
    }

    /**
     * Ends the highlight, if any, for good.
     */
    void end() {
        this.target = null;
    }

    /**
     * The target highlighted at the given time, or null once its time is up, it was ended, or it was collected. It
     * allocates nothing.
     */
    @Nullable
    T targetAt(long nowMillis) {
        if (this.target == null) {
            return null;
        }
        if (nowMillis >= this.endsAtMillis) {
            this.end();
            return null;
        }
        return this.target.get();
    }

}
