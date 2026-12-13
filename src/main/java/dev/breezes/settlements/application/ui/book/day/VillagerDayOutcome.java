package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * How an action ended, in the book's vocabulary. Day wire values are the constants' ordinals, so adding, removing,
 * or reordering constants changes the format.
 */
public enum VillagerDayOutcome {

    FINISHED(true),
    CUT_SHORT(true),
    INTERRUPTED(true),
    STOPPED(true),

    /**
     * The time to start ran out without a specific cause in the outcome.
     */
    NO_TIME(false),

    /**
     * The action's block had no time within the villager's waking window.
     */
    OFF_HOURS(false),

    /**
     * The clock passed the action's start window before its block became current.
     */
    SKIPPED(false),

    COULD_NOT(false);

    private final boolean actionStarted;

    VillagerDayOutcome(boolean actionStarted) {
        this.actionStarted = actionStarted;
    }

    /**
     * Returns whether an action with this outcome had started running.
     */
    public boolean impliesActionStarted() {
        return this.actionStarted;
    }

    /**
     * Maps a runtime ending reason to a player-facing outcome.
     *
     * @param reason the non-null ending reason
     * @param cause  the expiry cause for START_WINDOW_EXPIRED, null for every other reason
     * @throws NullPointerException     if the ending reason is null
     * @throws IllegalArgumentException if the cause is missing for START_WINDOW_EXPIRED, or present for another reason
     */
    public static VillagerDayOutcome of(ExecutionEndingReason reason, @Nullable StartWindowExpiryCause cause) {
        Validate.notNull(reason, "Day outcome ending reason must not be null");
        Validate.isTrue((reason == ExecutionEndingReason.START_WINDOW_EXPIRED) == (cause != null),
                "Day outcome must have an expiry cause exactly when the ending reason is START_WINDOW_EXPIRED, "
                        + "not reason %s with cause %s", reason, cause);
        // Group runtime reasons so the wire vocabulary can stay stable as those reasons change
        return switch (reason) {
            case COMPLETED -> FINISHED;
            case BLOCK_BOUNDARY_CAP_REACHED -> CUT_SHORT;
            case DISPLACED_BY_ANOTHER_ACTION, ACTIVITY_NO_LONGER_ADMITS -> INTERRUPTED;
            case RUN_CEILING_REACHED, CLOCK_JUMP_DETECTED, EXCEPTION_WHILE_RUNNING, RUNTIME_RETIRED -> STOPPED;
            case START_WINDOW_EXPIRED -> switch (cause) {
                case EARLIER_PLANNED_WORK, ANOTHER_ADMITTED_ACTION, ACTIVITY_EXCLUDED_PLANNED_WORK -> NO_TIME;
                case OUTSIDE_WAKING_WINDOW -> OFF_HOURS;
                case CLOCK_ADVANCED_PAST_BLOCK -> SKIPPED;
            };
            case PRECONDITIONS_FAILED, MISSING_FROM_CATALOG, EXCEPTION_BEFORE_START -> COULD_NOT;
        };
    }

}
