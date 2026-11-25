package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static dev.breezes.settlements.application.ai.inference.plan.PlanningOutcomeResult.COMPLETED;
import static dev.breezes.settlements.application.ai.inference.plan.PlanningOutcomeResult.CROWDED_OUT;
import static dev.breezes.settlements.application.ai.inference.plan.PlanningOutcomeResult.CUT_SHORT;
import static dev.breezes.settlements.application.ai.inference.plan.PlanningOutcomeResult.NOT_FEASIBLE;
import static dev.breezes.settlements.application.ai.inference.plan.PlanningOutcomeResult.OVERRIDDEN;
import static dev.breezes.settlements.application.ai.inference.plan.PlanningOutcomeResult.SCHEDULED_OUTSIDE_WAKING_HOURS;
import static dev.breezes.settlements.application.ai.inference.plan.PlanningOutcomeResult.UNRELATED_TO_PLAN;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PlanningOutcomeResultTest {

    /**
     * The planner vocabulary, written out independently of the production mapping. Every ending reason except
     * START_WINDOW_EXPIRED, whose result depends on the expiry cause.
     */
    private static final Map<ExecutionEndingReason, PlanningOutcomeResult> EXPECTED_BY_ENDING_REASON = Map.ofEntries(
            Map.entry(ExecutionEndingReason.COMPLETED, COMPLETED),
            Map.entry(ExecutionEndingReason.PRECONDITIONS_FAILED, NOT_FEASIBLE),
            Map.entry(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, CUT_SHORT),
            Map.entry(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION, OVERRIDDEN),
            Map.entry(ExecutionEndingReason.ACTIVITY_NO_LONGER_ADMITS, OVERRIDDEN),
            Map.entry(ExecutionEndingReason.MISSING_FROM_CATALOG, UNRELATED_TO_PLAN),
            Map.entry(ExecutionEndingReason.EXCEPTION_BEFORE_START, UNRELATED_TO_PLAN),
            Map.entry(ExecutionEndingReason.EXCEPTION_WHILE_RUNNING, UNRELATED_TO_PLAN),
            Map.entry(ExecutionEndingReason.RUN_CEILING_REACHED, UNRELATED_TO_PLAN),
            Map.entry(ExecutionEndingReason.CLOCK_JUMP_DETECTED, UNRELATED_TO_PLAN),
            Map.entry(ExecutionEndingReason.RUNTIME_RETIRED, UNRELATED_TO_PLAN));

    private static final Map<StartWindowExpiryCause, PlanningOutcomeResult> EXPECTED_BY_EXPIRY_CAUSE = Map.of(
            StartWindowExpiryCause.EARLIER_PLANNED_WORK, CROWDED_OUT,
            StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW, SCHEDULED_OUTSIDE_WAKING_HOURS,
            StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION, OVERRIDDEN,
            StartWindowExpiryCause.ACTIVITY_EXCLUDED_PLANNED_WORK, OVERRIDDEN,
            StartWindowExpiryCause.CLOCK_ADVANCED_PAST_BLOCK, UNRELATED_TO_PLAN);

    @Test
    void expectedTables_coverEveryRuntimeValue() {
        // Arrange
        Set<ExecutionEndingReason> reasonsWithoutCause = EnumSet.allOf(ExecutionEndingReason.class);
        reasonsWithoutCause.remove(ExecutionEndingReason.START_WINDOW_EXPIRED);

        // Act, Assert
        assertEquals(reasonsWithoutCause, EXPECTED_BY_ENDING_REASON.keySet(),
                "A new ExecutionEndingReason needs a row in the expected table");
        assertEquals(EnumSet.allOf(StartWindowExpiryCause.class), EXPECTED_BY_EXPIRY_CAUSE.keySet(),
                "A new StartWindowExpiryCause needs a row in the expected table");
    }

    @TestFactory
    Stream<DynamicTest> fromEnding_mapsEachEndingReasonToItsPlannerResult() {
        return EXPECTED_BY_ENDING_REASON.entrySet().stream()
                .map(expected -> DynamicTest.dynamicTest(expected.getKey().name(), () ->
                        assertSame(expected.getValue(), PlanningOutcomeResult.fromEnding(expected.getKey(), null))));
    }

    @TestFactory
    Stream<DynamicTest> fromEnding_mapsEachExpiredStartWindowCauseToItsPlannerResult() {
        return EXPECTED_BY_EXPIRY_CAUSE.entrySet().stream()
                .map(expected -> DynamicTest.dynamicTest(expected.getKey().name(), () ->
                        assertSame(expected.getValue(), PlanningOutcomeResult.fromEnding(
                                ExecutionEndingReason.START_WINDOW_EXPIRED, expected.getKey()))));
    }

    @Test
    void fromEnding_keepsCutShortAndNeverStartedApart() {
        // Arrange
        PlanningOutcomeResult cutShort = PlanningOutcomeResult.fromEnding(
                ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, null);
        PlanningOutcomeResult crowdedOut = PlanningOutcomeResult.fromEnding(
                ExecutionEndingReason.START_WINDOW_EXPIRED, StartWindowExpiryCause.EARLIER_PLANNED_WORK);

        // Act, Assert
        assertNotEquals(cutShort, crowdedOut);
    }

    @Test
    void fromEnding_rejectsAnExpiredWindowWithoutACause() {
        // Act, Assert
        assertThrows(IllegalArgumentException.class,
                () -> PlanningOutcomeResult.fromEnding(ExecutionEndingReason.START_WINDOW_EXPIRED, null));
    }

    @Test
    void fromEnding_rejectsACauseOnAnyOtherEndingReason() {
        // Arrange
        Set<ExecutionEndingReason> otherReasons = EnumSet.allOf(ExecutionEndingReason.class);
        otherReasons.remove(ExecutionEndingReason.START_WINDOW_EXPIRED);

        // Act, Assert
        assertAll(otherReasons.stream().map(reason -> () -> assertThrows(IllegalArgumentException.class,
                () -> PlanningOutcomeResult.fromEnding(reason, StartWindowExpiryCause.EARLIER_PLANNED_WORK),
                reason.name())));
    }

}
