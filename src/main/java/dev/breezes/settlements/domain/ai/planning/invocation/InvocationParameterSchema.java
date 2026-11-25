package dev.breezes.settlements.domain.ai.planning.invocation;

import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;

/**
 * Accepted invocation parameters and their allowed values. Declared vocabularies are immutable snapshots.
 *
 * @param targetTypeVocabulary target type ids a supplied target filter may name; null means the parameter is not
 *                             accepted, and a non-null vocabulary must be nonempty and contain no nulls
 */
public record InvocationParameterSchema(@Nullable Set<ResourceLocation> targetTypeVocabulary) {

    /**
     * A schema that accepts no parameters.
     */
    public static final InvocationParameterSchema NONE = new InvocationParameterSchema(null);

    public InvocationParameterSchema {
        if (targetTypeVocabulary != null) {
            Validate.notEmpty(targetTypeVocabulary, "Target type vocabulary must not be empty; a null vocabulary declines the parameter");
            Validate.noNullElements(targetTypeVocabulary, "Target type vocabulary must not contain null");
            targetTypeVocabulary = Set.copyOf(targetTypeVocabulary);
        }
    }

    /**
     * Returns a rejection for arguments outside this schema, or empty when every supplied argument is accepted.
     * Omitted parameters are accepted. When several reasons apply, returns one of them.
     */
    Optional<InvocationRejection> findRejection(@Nonnull InvocationArguments arguments) {
        TargetTypeFilter targetTypeFilter = arguments.targetTypeFilter();
        if (targetTypeFilter != null) {
            if (this.targetTypeVocabulary == null) {
                return Optional.of(InvocationRejection.UNDECLARED_ARGUMENT);
            }
            Set<ResourceLocation> includedTypeIds = targetTypeFilter.includedTypeIds();
            boolean includedTypeIdsAllowed = includedTypeIds == null
                    || this.targetTypeVocabulary.containsAll(includedTypeIds);
            if (!includedTypeIdsAllowed || !this.targetTypeVocabulary.containsAll(targetTypeFilter.excludedTypeIds())) {
                return Optional.of(InvocationRejection.UNADVERTISED_TARGET_TYPE);
            }
        }
        return Optional.empty();
    }

}
