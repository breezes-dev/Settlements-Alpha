package dev.breezes.settlements.domain.ai.planning.invocation;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AmbientInvocationTest {

    @Test
    void isMinimumGameMinutesWithinBounds_acceptsBothBounds() {
        // Act
        boolean shortestAccepted =
                AmbientInvocation.isMinimumGameMinutesWithinBounds(AmbientInvocation.SHORTEST_MINIMUM_GAME_MINUTES);
        boolean longestAccepted =
                AmbientInvocation.isMinimumGameMinutesWithinBounds(AmbientInvocation.LONGEST_MINIMUM_GAME_MINUTES);

        // Assert
        assertTrue(shortestAccepted);
        assertTrue(longestAccepted);
    }

    @Test
    void isMinimumGameMinutesWithinBounds_rejectsOneMinuteOutsideEitherBound() {
        // Arrange
        int belowShortest = AmbientInvocation.SHORTEST_MINIMUM_GAME_MINUTES - 1;
        int aboveLongest = AmbientInvocation.LONGEST_MINIMUM_GAME_MINUTES + 1;

        // Act
        boolean belowShortestAccepted = AmbientInvocation.isMinimumGameMinutesWithinBounds(belowShortest);
        boolean aboveLongestAccepted = AmbientInvocation.isMinimumGameMinutesWithinBounds(aboveLongest);

        // Assert
        assertFalse(belowShortestAccepted);
        assertFalse(aboveLongestAccepted);
    }

    @Test
    void isMinimumGameMinutesWithinBounds_rejectsZero() {
        // Act
        boolean zeroAccepted = AmbientInvocation.isMinimumGameMinutesWithinBounds(0);

        // Assert
        assertFalse(zeroAccepted);
    }

    @Test
    void rejectsMinimumGameMinutesOutsideTheBounds() {
        // Arrange
        int belowShortest = AmbientInvocation.SHORTEST_MINIMUM_GAME_MINUTES - 1;
        int aboveLongest = AmbientInvocation.LONGEST_MINIMUM_GAME_MINUTES + 1;

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new AmbientInvocation("", belowShortest));
        assertThrows(IllegalArgumentException.class, () -> new AmbientInvocation("", aboveLongest));
    }

    @Test
    void minimumDuration_countsGameMinutesAtTheGameClockRate() {
        // Arrange
        int minutes = AmbientInvocation.LONGEST_MINIMUM_GAME_MINUTES;
        AmbientInvocation ambient = new AmbientInvocation("", minutes);

        // Act
        ClockTicks minimumDuration = ambient.minimumDuration();

        // Assert
        assertEquals(ClockTicks.of((long) minutes * GameTicks.TICKS_PER_GAME_HOUR / ClockTicks.MINUTES_PER_HOUR),
                minimumDuration);
    }

}
