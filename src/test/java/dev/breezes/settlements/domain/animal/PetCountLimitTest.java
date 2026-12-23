package dev.breezes.settlements.domain.animal;

import dev.breezes.settlements.domain.entities.Expertise;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PetCountLimitTest {

    private static final ToIntFunction<Expertise> RISING_LIMITS = Map.of(
            Expertise.NOVICE, 0,
            Expertise.APPRENTICE, 1,
            Expertise.JOURNEYMAN, 1,
            Expertise.EXPERT, 3,
            Expertise.MASTER, 4
    )::get;

    @Test
    void reportsTheNextRaise_whenThereIsRoomNowAndMoreLater() {
        // Act
        PetCountLimit countLimit = PetCountLimit.at(Expertise.APPRENTICE, 0, RISING_LIMITS);

        // Assert
        assertEquals(new PetCountLimit(0, 1, Expertise.EXPERT, 2), countLimit);
    }

    @Test
    void reportsTheNextRaise_whenFull() {
        // Act
        PetCountLimit countLimit = PetCountLimit.at(Expertise.JOURNEYMAN, 1, RISING_LIMITS);

        // Assert
        assertEquals(new PetCountLimit(1, 1, Expertise.EXPERT, 2), countLimit);
    }

    @Test
    void reportsNoRaise_whenNothingIsLeftToUnlock() {
        // Act
        PetCountLimit countLimit = PetCountLimit.at(Expertise.MASTER, 4, RISING_LIMITS);

        // Assert
        assertEquals(4, countLimit.limit());
        assertNull(countLimit.nextRaiseExpertise());
        assertEquals(0, countLimit.addedAtNextRaise());
    }

    @Test
    void reportsTheNextRaise_whenThereIsNoRoomYet() {
        // Act
        PetCountLimit countLimit = PetCountLimit.at(Expertise.NOVICE, 0, RISING_LIMITS);

        // Assert
        assertEquals(new PetCountLimit(0, 0, Expertise.APPRENTICE, 1), countLimit);
    }

    @Test
    void keepsACountOverTheLimit() {
        // Act
        PetCountLimit countLimit = PetCountLimit.at(Expertise.APPRENTICE, 2, RISING_LIMITS);

        // Assert
        assertEquals(2, countLimit.keptCount());
        assertEquals(1, countLimit.limit());
    }

    @Test
    void reportsNoRaise_whenLaterLimitsNeverExceedTodays() {
        // Arrange
        ToIntFunction<Expertise> loweredLater = expertise -> expertise == Expertise.NOVICE ? 2 : 1;

        // Act
        PetCountLimit countLimit = PetCountLimit.at(Expertise.NOVICE, 0, loweredLater);

        // Assert
        assertNull(countLimit.nextRaiseExpertise());
    }

}
