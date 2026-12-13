package dev.breezes.settlements.application.ai.brain;

import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ObservedStateStartTrackerTest {

    private final ObservedStateStartTracker<String> tracker = new ObservedStateStartTracker<>();

    @Test
    void start_isUnknown_beforeAnyObservation() {
        // Act and Assert
        assertNull(this.tracker.getValue());
        assertNull(this.tracker.getStart());
    }

    @Test
    void start_isUnknown_atTheFirstObservation() {
        // Act
        this.tracker.observe("work", 1_234L);

        // Assert
        assertEquals("work", this.tracker.getValue());
        assertNull(this.tracker.getStart());
    }

    @Test
    void start_staysUnknown_whileLaterObservationsAreUnchanged() {
        // Arrange
        this.tracker.observe("work", 1_234L);

        // Act
        this.tracker.observe("work", 2_345L);
        this.tracker.observe("work", 3_456L);

        // Assert
        assertNull(this.tracker.getStart());
    }

    @Test
    void start_isTheObservationTime_atTheFirstChange() {
        // Arrange
        this.tracker.observe("work", 1_234L);

        // Act
        this.tracker.observe("meet", 2_345L);

        // Assert
        assertEquals("meet", this.tracker.getValue());
        assertEquals(new CivilDateTime(2_345L), this.tracker.getStart());
    }

    @Test
    void start_moves_whenTheValueChangesAgain() {
        // Arrange
        this.tracker.observe("work", 1_234L);
        this.tracker.observe("meet", 2_345L);

        // Act
        this.tracker.observe("idle", 3_456L);

        // Assert
        assertEquals(new CivilDateTime(3_456L), this.tracker.getStart());
    }

    @Test
    void start_isKept_whenTheValueIsUnchanged() {
        // Arrange
        this.tracker.observe("work", 1_234L);
        this.tracker.observe("meet", 2_345L);

        // Act
        this.tracker.observe("meet", 3_456L);

        // Assert
        assertEquals(new CivilDateTime(2_345L), this.tracker.getStart());
    }

    @Test
    void start_isKept_whenAnEqualButDistinctValueIsObserved() {
        // Arrange
        ObservedStateStartTracker<ObservedPhase> phaseTracker = new ObservedStateStartTracker<>();
        phaseTracker.observe(new ObservedPhase("work"), 1_234L);
        phaseTracker.observe(new ObservedPhase("meet"), 2_345L);

        // Act
        phaseTracker.observe(new ObservedPhase("meet"), 3_456L);

        // Assert
        assertEquals(new CivilDateTime(2_345L), phaseTracker.getStart());
    }

    @Test
    void start_isUnknown_whenTheFirstObservationIsNull() {
        // Act
        this.tracker.observe(null, 1_234L);
        this.tracker.observe(null, 2_345L);

        // Assert
        assertNull(this.tracker.getValue());
        assertNull(this.tracker.getStart());
    }

    @Test
    void start_isTheObservationTime_whenTheValueChangesToNull() {
        // Arrange
        this.tracker.observe("work", 1_234L);

        // Act
        this.tracker.observe(null, 2_345L);

        // Assert
        assertNull(this.tracker.getValue());
        assertEquals(new CivilDateTime(2_345L), this.tracker.getStart());
    }

    @Test
    void start_isTheObservationTime_whenTheValueChangesFromNull() {
        // Arrange
        this.tracker.observe(null, 1_234L);

        // Act
        this.tracker.observe("work", 2_345L);

        // Assert
        assertEquals(new CivilDateTime(2_345L), this.tracker.getStart());
    }

    private record ObservedPhase(String name) {
    }

}
