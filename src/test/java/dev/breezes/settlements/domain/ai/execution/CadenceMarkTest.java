package dev.breezes.settlements.domain.ai.execution;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class CadenceMarkTest {

    private static final long MARK_TIME = 5_000L;

    @Test
    void new_whenTheVariationIsOutsideZeroToBelowOne_isRejected() {
        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> new CadenceMark(MARK_TIME, 1.0));
        assertThrows(IllegalArgumentException.class, () -> new CadenceMark(MARK_TIME, -0.1));
    }

}
