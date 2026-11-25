package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.domain.ai.behavior.contracts.IBehavior;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCreationRequest;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A catalog that describes only the behaviors it is given, each with a fixed estimated duration. Every other
 * behavior is absent.
 */
public final class FixedDurationBehaviorCatalog implements IBehaviorCatalog {

    private final Map<BehaviorKey, BehaviorPlanningMetadata> descriptors = new HashMap<>();

    public FixedDurationBehaviorCatalog describing(BehaviorKey key, int estimatedTicks) {
        this.descriptors.put(key, BehaviorPlanningMetadata.builder()
                .key(key)
                .estimatedDuration(GameTicks.of(estimatedTicks))
                .build());
        return this;
    }

    public FixedDurationBehaviorCatalog describing(BehaviorPlanningMetadata descriptor) {
        this.descriptors.put(descriptor.getKey(), descriptor);
        return this;
    }

    @Override
    public Optional<BehaviorPlanningMetadata> getDescriptor(BehaviorKey key) {
        return Optional.ofNullable(this.descriptors.get(key));
    }

    @Override
    public Optional<BehaviorDisplayMetadata> getDisplayInfo(BehaviorKey key) {
        return Optional.empty();
    }

    @Override
    public Optional<IBehavior<BaseVillager>> createBehavior(BehaviorCreationRequest request) {
        return Optional.empty();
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
