package dev.breezes.settlements.application.ai.inference.plan;

import lombok.Builder;

/**
 * Wire representation of the constraints a PLAN request advertises for every villager's plan.
 */
@Builder
public record PlanningConstraintsDTO(
        int maxAgendaBlocks,
        int maxRepeatSequenceLength,
        int maxWeightedChoices,
        int maxChoiceWeight,
        int maxSituationalIntentions,
        int maxReasonCodePoints,
        int longestLatenessMinutes,
        int shortestAmbientMinutes,
        int longestAmbientMinutes,
        String latestBedtime,
        String latestWakeTomorrow,
        int sleepOffsetRangeMinutes,
        int breakMinutes
) {
}
