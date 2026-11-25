package dev.breezes.settlements.application.ai.planning;

import lombok.Builder;

import java.util.OptionalLong;
import java.util.function.Supplier;

/**
 * Deferred assembly of a PLAN request for an active planning generation. Server thread only.
 */
@Builder
record PlanRequestAssembly(DailyPlanningState planning,
                           DuePlanRequest due,
                           Supplier<OptionalLong> liveCalendarDay,
                           Supplier<PendingPlanRequest> assembleRequest) {

    /**
     * Returns whether this request must be discarded, scheduling a failure if its generation still awaits an answer.
     */
    boolean discardIfIneligible() {
        OptionalLong observedCalendarDay = this.liveCalendarDay.get();
        if (observedCalendarDay.isPresent()
                && this.planning.hasPendingSisRequest(this.due.calendarDay(), this.due.generation(),
                observedCalendarDay.getAsLong())) {
            return false;
        }

        this.failIfPending();
        return true;
    }

    void failIfPending() {
        this.planning.failPendingSisRequest(this.due.calendarDay(), this.due.generation());
    }

}
