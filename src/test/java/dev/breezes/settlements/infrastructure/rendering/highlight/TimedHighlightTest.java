package dev.breezes.settlements.infrastructure.rendering.highlight;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class TimedHighlightTest {

    private static final long DURATION = 1_000L;
    private static final long START = 50_000L;

    private final Object first = new Object();
    private final Object second = new Object();
    private final TimedHighlight<Object> highlight = new TimedHighlight<>(DURATION);

    @Test
    void lastsForItsDurationAndNoLonger() {
        // Act
        this.highlight.start(this.first, START);

        // Assert
        assertSame(this.first, this.highlight.targetAt(START));
        assertSame(this.first, this.highlight.targetAt(START + DURATION - 1));
        assertNull(this.highlight.targetAt(START + DURATION));
    }

    @Test
    void startingAnother_movesTheHighlight_withItsOwnFullDuration() {
        // Arrange
        this.highlight.start(this.first, START);
        long secondStart = START + DURATION / 2;

        // Act
        this.highlight.start(this.second, secondStart);

        // Assert
        assertSame(this.second, this.highlight.targetAt(START + DURATION));
        assertNull(this.highlight.targetAt(secondStart + DURATION));
    }

    @Test
    void startingTheSameTargetAgain_restartsItsTime() {
        // Arrange
        this.highlight.start(this.first, START);

        // Act
        this.highlight.start(this.first, START + DURATION - 1);

        // Assert
        assertSame(this.first, this.highlight.targetAt(START + DURATION));
    }

    @Test
    void endedEarly_staysEndedWithinItsDuration() {
        // Arrange
        this.highlight.start(this.first, START);

        // Act
        this.highlight.end();

        // Assert
        assertNull(this.highlight.targetAt(START + 1));
    }

    @Test
    void nothingIsHighlighted_beforeTheFirstStart() {
        // Act and assert
        assertNull(this.highlight.targetAt(START));
    }

}
