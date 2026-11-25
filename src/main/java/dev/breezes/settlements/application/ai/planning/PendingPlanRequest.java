package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.inference.plan.PlanningRequestCapture;
import dev.breezes.settlements.application.ai.inference.plan.PlanningVillagerRequest;

/**
 * An assembled PLAN request waiting to be sent, and the planning state its response answers into.
 *
 * @param capture the record of what the request advertised, which the response is decoded against
 * @param request the villager's entry in the batch request, built from the capture
 */
record PendingPlanRequest(DailyPlanningState planning, PlanningRequestCapture capture, PlanningVillagerRequest request) {
}
