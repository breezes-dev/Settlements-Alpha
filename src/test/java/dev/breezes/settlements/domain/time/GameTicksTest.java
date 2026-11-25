package dev.breezes.settlements.domain.time;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GameTicksTest {

    @Test
    void getAsGameMinutesRoundedUp_keepsAWholeNumberOfMinutes() {
        // Arrange
        GameTicks threeGameHours = GameTicks.hours(3);

        // Act
        int minutes = threeGameHours.getAsGameMinutesRoundedUp();

        // Assert
        assertEquals(180, minutes);
    }

    @Test
    void getAsGameMinutesRoundedUp_roundsAPartialMinuteUp() {
        // Arrange — one tick is less than a game minute
        GameTicks oneTick = GameTicks.of(1);

        // Act
        int minutes = oneTick.getAsGameMinutesRoundedUp();

        // Assert
        assertEquals(1, minutes);
    }

    @Test
    void getAsGameMinutesRoundedUp_isZeroForNoTime() {
        // Arrange
        GameTicks none = GameTicks.of(0);

        // Act
        int minutes = none.getAsGameMinutesRoundedUp();

        // Assert
        assertEquals(0, minutes);
    }

}
