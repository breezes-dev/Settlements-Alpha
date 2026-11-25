package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * The wire form of one behavior offered on a PLAN request's menu.
 */
@Builder
public record PlanningMenuOptionDTO(
        String id,
        String description,
        String category,
        String intensity,
        int estimatedMinutes,
        List<String> uses,
        PlanningParametersDTO parameters
) {

    /**
     * Returns the wire form of the option, described by its planning metadata, with its uses and target type vocabulary
     * sorted.
     *
     * @throws IllegalArgumentException if the metadata describes a different behavior
     */
    public static PlanningMenuOptionDTO from(@Nonnull BehaviorOption option, @Nonnull BehaviorPlanningMetadata metadata) {
        Validate.isTrue(metadata.getKey().equals(option.behaviorKey()),
                "Menu option %s described by the planning metadata of %s", option.behaviorKey(), metadata.getKey());
        List<String> sortedUses = option.supportedInvocationMethods().stream()
                .map(Enum::name)
                .sorted()
                .toList();
        return PlanningMenuOptionDTO.builder()
                .id(option.behaviorKey().id())
                .description(metadata.getDescription())
                .category(metadata.getCategory().name())
                .intensity(metadata.getIntensity().name())
                .estimatedMinutes(metadata.getEstimatedDuration().getAsGameMinutes())
                .uses(sortedUses)
                .parameters(PlanningParametersDTO.from(option.parameterSchema()))
                .build();
    }

}
