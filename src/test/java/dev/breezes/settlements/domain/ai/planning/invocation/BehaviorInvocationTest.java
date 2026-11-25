package dev.breezes.settlements.domain.ai.planning.invocation;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class BehaviorInvocationTest {

    @Test
    void rejectsTheReservedAmbientId() {
        // Arrange
        BehaviorKey ambientKey = BehaviorKey.of(AmbientInvocation.ID);

        // Act, Assert
        assertThrows(IllegalArgumentException.class,
                () -> new BehaviorInvocation(ambientKey, "", InvocationArguments.NONE));
    }

}
