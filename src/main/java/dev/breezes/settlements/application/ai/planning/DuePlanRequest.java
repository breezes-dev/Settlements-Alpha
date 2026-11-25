package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.time.TimeOfDay;

/**
 * A SIS PLAN request the planning state has marked in flight and that still has to be assembled and queued.
 *
 * @param calendarDay the day the request plans
 * @param generation  the planning request the response will answer
 * @param nominalWake the nominal wake the planned day starts from
 */
record DuePlanRequest(long calendarDay, PlanningGeneration generation, TimeOfDay nominalWake) {
}
