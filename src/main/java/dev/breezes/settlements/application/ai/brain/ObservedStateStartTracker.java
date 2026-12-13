package dev.breezes.settlements.application.ai.brain;

import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Getter;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Tracks the start of an observed state. Equal values represent the same state.
 *
 * @param <T> the type of the observed value
 */
final class ObservedStateStartTracker<T> {

    private boolean hasObserved;

    /**
     * The last observed value, or null before the first observation or when the observed value is null.
     */
    @Getter
    @Nullable
    private T value;

    /**
     * The civil time of the last observed change, or null until the first change is observed.
     */
    @Getter
    @Nullable
    private CivilDateTime start;

    /**
     * Records an observation. Allocates a CivilDateTime only when the observed value changes.
     *
     * @param observedValue the observed value, with null treated as a distinct state
     * @param dayTime       the world's day time when observed, in ticks
     */
    void observe(@Nullable T observedValue, long dayTime) {
        // The initial state may have begun before the first observation
        if (!this.hasObserved) {
            this.hasObserved = true;
            this.value = observedValue;
            return;
        }

        if (Objects.equals(this.value, observedValue)) {
            return;
        }

        this.value = observedValue;
        this.start = new CivilDateTime(dayTime);
    }

}
