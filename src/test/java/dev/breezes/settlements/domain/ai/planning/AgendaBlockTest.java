package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgendaBlockTest {

    @Test
    void builderUsesTheDefaultLateness_whenLatenessIsOmitted() {
        // Act
        AgendaBlock block = blockBuilder().build();

        // Assert
        assertEquals(AgendaBlock.DEFAULT_MAX_LATENESS_MINUTES, block.maxLatenessMinutes());
    }

    @Test
    void builderKeepsAnExplicitStrictLateness() {
        // Act
        AgendaBlock block = blockBuilder().maxLatenessMinutes(0).build();

        // Assert
        assertEquals(0, block.maxLatenessMinutes());
    }

    @Test
    void defaultLatenessLiesWithinTheAcceptedDomain() {
        // Act, Assert
        assertDoesNotThrow(() -> blockBuilder().maxLatenessMinutes(AgendaBlock.DEFAULT_MAX_LATENESS_MINUTES).build());
    }

    @Test
    void acceptsStrictAndTheLongestLateness() {
        // Act, Assert
        assertDoesNotThrow(() -> blockBuilder().maxLatenessMinutes(0).build());
        assertDoesNotThrow(() -> blockBuilder().maxLatenessMinutes(AgendaBlock.LONGEST_MAX_LATENESS_MINUTES).build());
    }

    @Test
    void rejectsLatenessOneMinuteOutsideEitherBound() {
        // Arrange
        int belowStrict = -1;
        int aboveLongest = AgendaBlock.LONGEST_MAX_LATENESS_MINUTES + 1;

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> blockBuilder().maxLatenessMinutes(belowStrict).build());
        assertThrows(IllegalArgumentException.class, () -> blockBuilder().maxLatenessMinutes(aboveLongest).build());
    }

    @Test
    void maxLateness_countsCivilMinutesAtTheGameClockRate() {
        // Arrange
        int minutes = AgendaBlock.LONGEST_MAX_LATENESS_MINUTES;
        AgendaBlock block = blockBuilder().maxLatenessMinutes(minutes).build();

        // Act
        GameTicks maxLateness = block.maxLateness();

        // Assert
        assertEquals(GameTicks.of(minutes * GameTicks.TICKS_PER_GAME_HOUR / ClockTicks.MINUTES_PER_HOUR), maxLateness);
    }

    private static AgendaBlock.AgendaBlockBuilder blockBuilder() {
        return AgendaBlock.builder()
                .at(CivilTimeOfDay.of(TimeOfDay.AT_08_00))
                .gapFilling(new AgendaGapFilling.AmbientFilling());
    }

}
