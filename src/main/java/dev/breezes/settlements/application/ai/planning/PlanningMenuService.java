package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.catalog.BehaviorPoolResolver;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.WeightedBehavior;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationParameterSchema;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Builds a villager's planning menu: the catalog behaviors a plan may author for it, where each may appear, and which
 * target types a plan may name for each. The menu describes capability, not preference. Server-side only.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class PlanningMenuService {

    private final BehaviorPoolResolver behaviorPoolResolver;

    /**
     * Returns the menu for a villager of the profession, with each eligibility tag's members read from
     * {@code registryAccess} on this call.
     */
    public Map<BehaviorKey, BehaviorOption> buildMenu(@Nonnull VillagerProfessionKey profession,
                                                      @Nonnull RegistryAccess registryAccess) {
        Map<BehaviorKey, BehaviorOption> menu = new LinkedHashMap<>();
        for (WeightedBehavior available : this.behaviorPoolResolver.resolve(profession)) {
            BehaviorPlanningMetadata descriptor = available.descriptor();
            if (descriptor.getPlanUses().isEmpty()) {
                continue;
            }

            menu.put(descriptor.getKey(), new BehaviorOption(descriptor.getKey(), descriptor.getPlanUses(),
                    resolveParameterSchema(descriptor, registryAccess)));
        }

        return Collections.unmodifiableMap(menu);
    }

    private static InvocationParameterSchema resolveParameterSchema(BehaviorPlanningMetadata descriptor,
                                                                     RegistryAccess registryAccess) {
        TagKey<?> eligibilityTag = descriptor.getTargetEligibilityTag();
        if (eligibilityTag == null) {
            return InvocationParameterSchema.NONE;
        }

        Set<ResourceLocation> memberIds = readTagMemberIds(eligibilityTag, registryAccess);
        // The schema refuses an empty vocabulary, so a tag with no members advertises no parameter.
        return memberIds.isEmpty() ? InvocationParameterSchema.NONE : new InvocationParameterSchema(memberIds);
    }

    // The generic parameter captures the wildcard of the tag's element type, so its registry is typed to match.
    private static <T> Set<ResourceLocation> readTagMemberIds(TagKey<T> tag, RegistryAccess registryAccess) {
        Set<ResourceLocation> memberIds = new HashSet<>();
        for (Holder<T> member : registryAccess.registryOrThrow(tag.registry()).getTagOrEmpty(tag)) {
            member.unwrapKey().ifPresent(key -> memberIds.add(key.location()));
        }

        return memberIds;
    }

}
