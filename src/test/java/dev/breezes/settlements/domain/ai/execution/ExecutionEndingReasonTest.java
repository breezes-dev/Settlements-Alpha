package dev.breezes.settlements.domain.ai.execution;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExecutionEndingReasonTest {

    @Test
    void impliesActionStarted_isFalseOnlyForReasonsThatEndAnActionBeforeItStarts() {
        // Arrange
        Set<ExecutionEndingReason> expectedNeverStartedReasons = EnumSet.of(
                ExecutionEndingReason.MISSING_FROM_CATALOG,
                ExecutionEndingReason.PRECONDITIONS_FAILED,
                ExecutionEndingReason.START_WINDOW_EXPIRED,
                ExecutionEndingReason.EXCEPTION_BEFORE_START);

        // Act
        Set<ExecutionEndingReason> neverStartedReasons = Arrays.stream(ExecutionEndingReason.values())
                .filter(reason -> !reason.impliesActionStarted())
                .collect(Collectors.toSet());

        // Assert
        assertEquals(expectedNeverStartedReasons, neverStartedReasons);
    }

}
