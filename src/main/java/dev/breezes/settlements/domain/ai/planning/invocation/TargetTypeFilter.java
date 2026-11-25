package dev.breezes.settlements.domain.ai.planning.invocation;

import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Set;

/**
 * Target types that narrow a behavior's eligible targets without identifying individuals. A type id is the target's
 * registry id, in the registry of the behavior's eligibility tag.
 * A filter only narrows: it never admits a target the behavior would not already accept.
 * Type id sets are immutable snapshots.
 *
 * @param includedTypeIds type ids a target must match one of; null applies no inclusion restriction; empty set admits no targets
 * @param excludedTypeIds type ids that are refused, even when also included; an empty set excludes no targets
 */
public record TargetTypeFilter(@Nullable Set<ResourceLocation> includedTypeIds, Set<ResourceLocation> excludedTypeIds) {

    public TargetTypeFilter {
        if (includedTypeIds != null) {
            Validate.noNullElements(includedTypeIds, "Target type filter included type ids must not contain null");
            includedTypeIds = Set.copyOf(includedTypeIds);
        }

        Validate.notNull(excludedTypeIds, "Target type filter excluded type ids must not be null");
        Validate.noNullElements(excludedTypeIds, "Target type filter excluded type ids must not contain null");
        excludedTypeIds = Set.copyOf(excludedTypeIds);
    }

    /**
     * Returns whether this filter admits a target of the type.
     * <p>
     * The target must already satisfy the behavior's eligibility rules; this method checks only its type id.
     */
    public boolean admitsTargetType(@Nonnull ResourceLocation typeId) {
        if (this.excludedTypeIds.contains(typeId)) {
            return false;
        }

        return this.includedTypeIds == null || this.includedTypeIds.contains(typeId);
    }

}
