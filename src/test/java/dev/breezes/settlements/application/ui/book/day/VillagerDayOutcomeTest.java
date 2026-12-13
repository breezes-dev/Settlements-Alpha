package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

class VillagerDayOutcomeTest {

    private static final Map<ExecutionEndingReason, VillagerDayOutcome> OUTCOME_BY_REASON_WITHOUT_EXPIRY =
            new EnumMap<>(Map.ofEntries(
                    Map.entry(ExecutionEndingReason.COMPLETED, VillagerDayOutcome.FINISHED),
                    Map.entry(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, VillagerDayOutcome.CUT_SHORT),
                    Map.entry(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION, VillagerDayOutcome.INTERRUPTED),
                    Map.entry(ExecutionEndingReason.ACTIVITY_NO_LONGER_ADMITS, VillagerDayOutcome.INTERRUPTED),
                    Map.entry(ExecutionEndingReason.RUN_CEILING_REACHED, VillagerDayOutcome.STOPPED),
                    Map.entry(ExecutionEndingReason.CLOCK_JUMP_DETECTED, VillagerDayOutcome.STOPPED),
                    Map.entry(ExecutionEndingReason.EXCEPTION_WHILE_RUNNING, VillagerDayOutcome.STOPPED),
                    Map.entry(ExecutionEndingReason.RUNTIME_RETIRED, VillagerDayOutcome.STOPPED),
                    Map.entry(ExecutionEndingReason.PRECONDITIONS_FAILED, VillagerDayOutcome.COULD_NOT),
                    Map.entry(ExecutionEndingReason.MISSING_FROM_CATALOG, VillagerDayOutcome.COULD_NOT),
                    Map.entry(ExecutionEndingReason.EXCEPTION_BEFORE_START, VillagerDayOutcome.COULD_NOT)));

    private static final Map<StartWindowExpiryCause, VillagerDayOutcome> OUTCOME_BY_EXPIRY_CAUSE =
            new EnumMap<>(Map.of(
                    StartWindowExpiryCause.EARLIER_PLANNED_WORK, VillagerDayOutcome.NO_TIME,
                    StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION, VillagerDayOutcome.NO_TIME,
                    StartWindowExpiryCause.ACTIVITY_EXCLUDED_PLANNED_WORK, VillagerDayOutcome.NO_TIME,
                    StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW, VillagerDayOutcome.OFF_HOURS,
                    StartWindowExpiryCause.CLOCK_ADVANCED_PAST_BLOCK, VillagerDayOutcome.SKIPPED));

    @Test
    void of_everyReasonWithoutExpiry_mapsToItsOutcome() {
        // Arrange
        // Require an expected outcome for each non-expiry reason so a newly added reason fails here

        // Act & Assert
        for (ExecutionEndingReason reason : ExecutionEndingReason.values()) {
            if (reason == ExecutionEndingReason.START_WINDOW_EXPIRED) {
                continue;
            }
            Assertions.assertEquals(OUTCOME_BY_REASON_WITHOUT_EXPIRY.get(reason), VillagerDayOutcome.of(reason, null),
                    reason.name());
        }
    }

    @Test
    void of_everyExpiryCause_mapsToItsOutcome() {
        // Arrange
        // The table must name every cause, so a cause added to the runtime fails here

        // Act & Assert
        for (StartWindowExpiryCause cause : StartWindowExpiryCause.values()) {
            Assertions.assertEquals(OUTCOME_BY_EXPIRY_CAUSE.get(cause),
                    VillagerDayOutcome.of(ExecutionEndingReason.START_WINDOW_EXPIRED, cause), cause.name());
        }
    }

    @Test
    void of_everyReasonAndExpiryCause_reportsWhetherTheActionStarted() {
        // Arrange
        // Define which reasons imply a start independently of the outcome mapping so misclassifications fail
        Set<ExecutionEndingReason> startedReasons = EnumSet.of(ExecutionEndingReason.COMPLETED,
                ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION,
                ExecutionEndingReason.ACTIVITY_NO_LONGER_ADMITS, ExecutionEndingReason.RUN_CEILING_REACHED,
                ExecutionEndingReason.CLOCK_JUMP_DETECTED, ExecutionEndingReason.EXCEPTION_WHILE_RUNNING,
                ExecutionEndingReason.RUNTIME_RETIRED);

        // Act & Assert
        for (ExecutionEndingReason reason : ExecutionEndingReason.values()) {
            if (reason == ExecutionEndingReason.START_WINDOW_EXPIRED) {
                for (StartWindowExpiryCause cause : StartWindowExpiryCause.values()) {
                    Assertions.assertFalse(VillagerDayOutcome.of(reason, cause).impliesActionStarted(), cause.name());
                }
                continue;
            }
            Assertions.assertEquals(startedReasons.contains(reason),
                    VillagerDayOutcome.of(reason, null).impliesActionStarted(), reason.name());
        }
    }

    @Test
    void of_startWindowExpiredWithoutCause_isRejected() {
        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> VillagerDayOutcome.of(ExecutionEndingReason.START_WINDOW_EXPIRED, null));
    }

    @Test
    void of_causeOnAnyOtherReason_isRejected() {
        // Act & Assert
        for (ExecutionEndingReason reason : ExecutionEndingReason.values()) {
            if (reason == ExecutionEndingReason.START_WINDOW_EXPIRED) {
                continue;
            }
            Assertions.assertThrows(IllegalArgumentException.class,
                    () -> VillagerDayOutcome.of(reason, StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW), reason.name());
        }
    }

}
