package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.domain.ai.planning.invocation.InvocationParameterSchema;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * The wire form of the arguments a menu option accepts in a PLAN request.
 */
public record PlanningParametersDTO(@Nullable TargetTypeParameter targetTypes) {

    /**
     * Returns the wire form of the schema, with its target type vocabulary sorted.
     */
    public static PlanningParametersDTO from(@Nonnull InvocationParameterSchema schema) {
        Set<ResourceLocation> vocabulary = schema.targetTypeVocabulary();
        if (vocabulary == null) {
            return new PlanningParametersDTO(null);
        }

        List<String> sortedVocabulary = vocabulary.stream()
                .map(ResourceLocation::toString)
                .sorted()
                .toList();
        return new PlanningParametersDTO(new TargetTypeParameter(sortedVocabulary));
    }

    /**
     * The wire form of an accepted target type filter parameter.
     */
    public record TargetTypeParameter(List<String> vocabulary) {
    }

}
