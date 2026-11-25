package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The wire form of one recent execution outcome in a PLAN request.
 */
@Builder
public record ExecutionOutcomeDTO(
        String id,
        String origin,
        @Nullable String situationalTier,
        @Nullable PlannedDayMomentDTO startedAt,
        PlannedDayMomentDTO endedAt,
        String result
) {

    /**
     * Returns the wire form of the outcome, with its moments relative to the planned day.
     */
    public static ExecutionOutcomeDTO from(@Nonnull ExecutionOutcome outcome, long plannedCalendarDay) {
        SituationalTier situationalTier = outcome.situationalTier();
        CivilDateTime startedAt = outcome.startedAt();
        return ExecutionOutcomeDTO.builder()
                .id(outcome.behaviorKey().id())
                .origin(outcome.origin().name())
                .situationalTier(situationalTier == null ? null : situationalTier.name())
                .startedAt(startedAt == null ? null : PlanningWireTime.toPlannedDayMoment(startedAt, plannedCalendarDay))
                .endedAt(PlanningWireTime.toPlannedDayMoment(outcome.endedAt(), plannedCalendarDay))
                .result(PlanningOutcomeResult.fromEnding(outcome.endingReason(), outcome.startWindowExpiryCause()).name())
                .build();
    }

}
