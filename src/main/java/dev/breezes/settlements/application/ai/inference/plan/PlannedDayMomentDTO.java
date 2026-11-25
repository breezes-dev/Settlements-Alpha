package dev.breezes.settlements.application.ai.inference.plan;

/**
 * The wire form of a moment relative to the planned day in a PLAN request.
 */
public record PlannedDayMomentDTO(int dayOffset, String time) {
}
