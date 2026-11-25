package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.world.CivilDateTime;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.ArrayDeque;
import java.util.List;

/**
 * A villager's recent execution outcomes in append order, bounded in count.
 * Not thread-safe; use only on the server thread.
 */
public final class ExecutionFeedbackLog {

    /**
     * Calendar days whose outcomes a snapshot includes, counting now's day.
     */
    public static final int RETAINED_CALENDAR_DAYS = 2;

    /**
     * Most outcomes the log retains.
     */
    public static final int MAX_RETAINED_OUTCOMES = 64;

    private final ArrayDeque<ExecutionOutcome> outcomes = new ArrayDeque<>(MAX_RETAINED_OUTCOMES + 1);

    /**
     * Appends an outcome after every retained one, then removes the earliest appended outcome when more than
     * MAX_RETAINED_OUTCOMES remain.
     */
    public void append(@Nonnull ExecutionOutcome outcome) {
        Validate.notNull(outcome, "Execution feedback outcome must not be null");
        this.outcomes.addLast(outcome);
        if (this.outcomes.size() > MAX_RETAINED_OUTCOMES) {
            this.outcomes.removeFirst();
        }
    }

    /**
     * Returns an immutable copy, in append order, of the outcomes that ended from the start of the earliest of the
     * RETAINED_CALENDAR_DAYS calendar days ending on now's day through now, inclusive. Append order need not follow the
     * end instants. The log is not modified. Each call allocates.
     */
    public List<ExecutionOutcome> snapshotOutcomes(@Nonnull CivilDateTime now) {
        long earliestRetainedCalendarDay = now.calendarDay() - (RETAINED_CALENDAR_DAYS - 1);
        return this.outcomes.stream()
                .filter(outcome -> outcome.endedAt().calendarDay() >= earliestRetainedCalendarDay
                        && !now.isBefore(outcome.endedAt()))
                .toList();
    }

}
