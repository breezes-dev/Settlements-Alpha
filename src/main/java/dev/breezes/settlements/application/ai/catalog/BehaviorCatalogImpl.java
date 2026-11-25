package dev.breezes.settlements.application.ai.catalog;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.di.catalog.BehaviorCatalogEntry;
import dev.breezes.settlements.domain.ai.behavior.contracts.IBehavior;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCreationRequest;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.CustomLog;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@ServerScope
@CustomLog(topic = "planning")
public class BehaviorCatalogImpl implements IBehaviorCatalog {

    /**
     * Safety margin for the run-duration warning, applied to the estimated duration after conversion from
     * {@link GameTicks} to {@link ClockTicks}.
     */
    private static final int MAX_RUN_DURATION_SAFETY_FACTOR = 2;

    private final Map<BehaviorKey, BehaviorPlanningMetadata> descriptors;
    private final Map<BehaviorKey, BehaviorDisplayMetadata> displayInfos;
    private final Map<BehaviorKey, Function<BehaviorCreationRequest, IBehavior<BaseVillager>>> factories;

    @Inject
    BehaviorCatalogImpl(Set<BehaviorCatalogEntry> entries) {
        this.descriptors = entries.stream()
                .collect(Collectors.toUnmodifiableMap(e -> e.descriptor().getKey(), BehaviorCatalogEntry::descriptor));
        this.displayInfos = entries.stream()
                .collect(Collectors.toUnmodifiableMap(e -> e.descriptor().getKey(), BehaviorCatalogEntry::displayInfo));
        this.factories = entries.stream()
                .collect(Collectors.toUnmodifiableMap(e -> e.descriptor().getKey(), BehaviorCatalogEntry::factory));

        // Ambient time and catalog behaviors share the invocation id namespace, so their ids must not collide.
        Validate.isTrue(!this.descriptors.containsKey(BehaviorKey.of(AmbientInvocation.ID)),
                "Behavior key '%s' is reserved for ambient invocations and cannot name a catalog behavior",
                AmbientInvocation.ID);
        this.descriptors.values().forEach(BehaviorCatalogImpl::validateRunDurationCeiling);
    }

    /**
     * Warns when a behavior's maximum run duration is below its estimated duration in clock ticks multiplied by
     * {@link #MAX_RUN_DURATION_SAFETY_FACTOR}. Does not reject the descriptor.
     */
    private static void validateRunDurationCeiling(@Nonnull BehaviorPlanningMetadata descriptor) {
        int estimatedAsWallClockTicks = descriptor.getEstimatedDuration().asClockTicks().getTicksAsInt();
        int maxRunDurationTicks = descriptor.getMaxRunDuration().getTicksAsInt();
        int minimumPlausibleTicks = estimatedAsWallClockTicks * MAX_RUN_DURATION_SAFETY_FACTOR;

        // Estimates are planning hints, not worst-case bounds, so warnings need case-by-case investigation.
        if (maxRunDurationTicks < minimumPlausibleTicks) {
            log.warn("Behavior '{}' has maxRunDuration ({} ticks) shorter than {}x its wall-clock-converted "
                            + "estimatedDuration ({} ticks) — it may be force-stopped mid-run on a typical execution",
                    descriptor.getKey().id(), maxRunDurationTicks, MAX_RUN_DURATION_SAFETY_FACTOR, estimatedAsWallClockTicks);
        }
    }

    @Override
    public Optional<BehaviorPlanningMetadata> getDescriptor(BehaviorKey key) {
        return Optional.ofNullable(this.descriptors.get(key));
    }

    @Override
    public Optional<BehaviorDisplayMetadata> getDisplayInfo(BehaviorKey key) {
        return Optional.ofNullable(this.displayInfos.get(key));
    }

    @Override
    public Optional<IBehavior<BaseVillager>> createBehavior(BehaviorCreationRequest request) {
        Function<BehaviorCreationRequest, IBehavior<BaseVillager>> factory =
                this.factories.get(request.invocation().behaviorKey());
        if (factory == null) {
            return Optional.empty();
        }
        return Optional.of(factory.apply(request));
    }

    @Override
    public boolean exists(BehaviorKey key) {
        return this.descriptors.containsKey(key);
    }

    @Override
    public List<BehaviorPlanningMetadata> getAllDescriptors() {
        return List.copyOf(this.descriptors.values());
    }

}
