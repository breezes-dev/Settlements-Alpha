package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.application.ai.inference.grounding.PersonaBundle;
import dev.breezes.settlements.application.ai.inference.grounding.Snapshot;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One villager's entry in a PLAN request.
 * <p>
 * Build it from domain values with fromDomain. The menu and nominal wake come from the capture, so the request offers
 * exactly what the villager's response is later decoded against.
 */
public record PlanningVillagerRequest(
        UUID villagerId,
        PersonaBundle persona,
        Snapshot snapshot,
        String dayType,
        String nominalWake,
        PlannedDayMomentDTO observationCutoff,
        List<PlanningMenuOptionDTO> menu,
        List<ExecutionOutcomeDTO> recentOutcomes,
        List<DemandDTO> demands,
        List<SurplusDTO> surplus
) {

    private static final Comparator<DemandDTO> DEMAND_ORDER = Comparator.comparingInt(DemandDTO::getPriority)
            .reversed()
            .thenComparing(DemandDTO::getToken);

    /**
     * Returns the request mapped from domain values: the menu sorted by behavior id and described by its metadata, the
     * outcomes in the order given, demands by descending priority then token, and surplus by token.
     *
     * @param menuMetadata   planning metadata for at least every behavior on the capture's menu
     * @param recentOutcomes outcomes in the order the villager recorded them
     * @throws IllegalArgumentException if a menu behavior has no planning metadata
     */
    @Builder(builderMethodName = "fromDomain")
    private static PlanningVillagerRequest mapFromDomain(@Nonnull UUID villagerId,
                                                         @Nonnull PlanningRequestCapture capture,
                                                         @Nonnull Map<BehaviorKey, BehaviorPlanningMetadata> menuMetadata,
                                                         @Nonnull PersonaBundle persona,
                                                         @Nonnull Snapshot snapshot,
                                                         @Nonnull PlanDayType dayType,
                                                         @Nonnull CivilDateTime observationCutoff,
                                                         @Nonnull List<ExecutionOutcome> recentOutcomes,
                                                         @Nonnull List<DemandDTO> demands,
                                                         @Nonnull List<SurplusDTO> surplus) {
        List<PlanningMenuOptionDTO> menu = capture.menu().values().stream()
                .sorted(Comparator.comparing(option -> option.behaviorKey().id()))
                .map(option -> toMenuOption(option, menuMetadata))
                .toList();
        List<ExecutionOutcomeDTO> outcomes = recentOutcomes.stream()
                .map(outcome -> ExecutionOutcomeDTO.from(outcome, capture.calendarDay()))
                .toList();
        return new PlanningVillagerRequest(
                villagerId,
                persona,
                snapshot,
                dayType.name(),
                PlanningWireTime.formatHalfHour(capture.nominalWake()),
                PlanningWireTime.toPlannedDayMoment(observationCutoff, capture.calendarDay()),
                menu,
                outcomes,
                demands.stream().sorted(DEMAND_ORDER).toList(),
                surplus.stream().sorted(Comparator.comparing(SurplusDTO::getToken)).toList());
    }

    private static PlanningMenuOptionDTO toMenuOption(@Nonnull BehaviorOption option,
                                                      @Nonnull Map<BehaviorKey, BehaviorPlanningMetadata> menuMetadata) {
        BehaviorPlanningMetadata metadata = menuMetadata.get(option.behaviorKey());
        Validate.isTrue(metadata != null, "Menu option %s has no planning metadata", option.behaviorKey());
        return PlanningMenuOptionDTO.from(option, metadata);
    }

}
