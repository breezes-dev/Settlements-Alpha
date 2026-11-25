package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * How an execution outcome bears on tomorrow's plan, as a PLAN request outcome's result.
 */
public enum PlanningOutcomeResult {

    COMPLETED,

    NOT_FEASIBLE,

    CUT_SHORT,

    CROWDED_OUT,

    SCHEDULED_OUTSIDE_WAKING_HOURS,

    OVERRIDDEN,

    UNRELATED_TO_PLAN;

    /**
     * Returns the result for an outcome's ending reason and start-window expiry cause.
     *
     * @param startWindowExpiryCause the outcome's start-window expiry cause; present exactly when the ending reason is
     *                               START_WINDOW_EXPIRED
     * @throws IllegalArgumentException if the cause is absent for START_WINDOW_EXPIRED or present for another reason
     */
    public static PlanningOutcomeResult fromEnding(@Nonnull ExecutionEndingReason endingReason,
                                                   @Nullable StartWindowExpiryCause startWindowExpiryCause) {
        Validate.notNull(endingReason, "Ending reason must not be null");
        Validate.isTrue((endingReason == ExecutionEndingReason.START_WINDOW_EXPIRED) == (startWindowExpiryCause != null),
                "Start window expiry cause must be present exactly when the ending reason is START_WINDOW_EXPIRED, "
                        + "not ending reason %s with cause %s", endingReason, startWindowExpiryCause);
        return switch (endingReason) {
            case COMPLETED -> COMPLETED;
            case PRECONDITIONS_FAILED -> NOT_FEASIBLE;
            case BLOCK_BOUNDARY_CAP_REACHED -> CUT_SHORT;
            case DISPLACED_BY_ANOTHER_ACTION, ACTIVITY_NO_LONGER_ADMITS -> OVERRIDDEN;
            case START_WINDOW_EXPIRED -> fromExpiredStartWindow(startWindowExpiryCause);
            case MISSING_FROM_CATALOG, EXCEPTION_BEFORE_START, EXCEPTION_WHILE_RUNNING, RUN_CEILING_REACHED,
                 CLOCK_JUMP_DETECTED, RUNTIME_RETIRED -> UNRELATED_TO_PLAN;
        };
    }

    private static PlanningOutcomeResult fromExpiredStartWindow(@Nonnull StartWindowExpiryCause startWindowExpiryCause) {
        return switch (startWindowExpiryCause) {
            case EARLIER_PLANNED_WORK -> CROWDED_OUT;
            case OUTSIDE_WAKING_WINDOW -> SCHEDULED_OUTSIDE_WAKING_HOURS;
            case ANOTHER_ADMITTED_ACTION, ACTIVITY_EXCLUDED_PLANNED_WORK -> OVERRIDDEN;
            case CLOCK_ADVANCED_PAST_BLOCK -> UNRELATED_TO_PLAN;
        };
    }

}
