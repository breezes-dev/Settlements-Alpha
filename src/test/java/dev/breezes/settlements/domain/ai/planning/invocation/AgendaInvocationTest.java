package dev.breezes.settlements.domain.ai.planning.invocation;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgendaInvocationTest {

    // A supplementary-plane character: one code point, two UTF-16 units
    private static final String FISH_EMOJI = new String(Character.toChars(0x1F41F));

    private static final int ANY_VALID_MINUTES =
            (AmbientInvocation.SHORTEST_MINIMUM_GAME_MINUTES + AmbientInvocation.LONGEST_MINIMUM_GAME_MINUTES) / 2;

    @Test
    void isReasonWithinLimit_acceptsReasonAtTheLimit() {
        // Arrange
        String reason = "a".repeat(AgendaInvocation.MAX_REASON_CODE_POINTS);

        // Act
        boolean withinLimit = AgendaInvocation.isReasonWithinLimit(reason);

        // Assert
        assertTrue(withinLimit);
    }

    @Test
    void isReasonWithinLimit_rejectsReasonOneCodePointOverTheLimit() {
        // Arrange
        String reason = "a".repeat(AgendaInvocation.MAX_REASON_CODE_POINTS + 1);

        // Act
        boolean withinLimit = AgendaInvocation.isReasonWithinLimit(reason);

        // Assert
        assertFalse(withinLimit);
    }

    @Test
    void isReasonWithinLimit_countsCodePointsRatherThanUtf16Units() {
        // Arrange
        String reason = FISH_EMOJI.repeat(AgendaInvocation.MAX_REASON_CODE_POINTS);

        // Act
        boolean withinLimit = AgendaInvocation.isReasonWithinLimit(reason);

        // Assert
        assertTrue(withinLimit);
    }

    @Test
    void invocationsAcceptAnEmptyReason() {
        // Act, Assert
        assertDoesNotThrow(() -> new BehaviorInvocation(BehaviorKey.FISHING, "", InvocationArguments.NONE));
        assertDoesNotThrow(() -> new AmbientInvocation("", ANY_VALID_MINUTES));
    }

    @Test
    void invocationsRejectReasonOverTheLimit() {
        // Arrange
        String reason = "a".repeat(AgendaInvocation.MAX_REASON_CODE_POINTS + 1);

        // Act, Assert
        assertThrows(IllegalArgumentException.class,
                () -> new BehaviorInvocation(BehaviorKey.FISHING, reason, InvocationArguments.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> new AmbientInvocation(reason, ANY_VALID_MINUTES));
    }

}
