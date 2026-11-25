package dev.breezes.settlements.domain.ai.catalog;

import dev.breezes.settlements.domain.ai.behavior.contracts.IBehavior;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;

import java.util.List;
import java.util.Optional;

/**
 * Catalog of behavior variants, independent of profession availability.
 * <p>
 * Registration is consistent across metadata lookups and behavior creation: a key is either registered for all
 * lookups or absent from the catalog.
 */
public interface IBehaviorCatalog {

    /**
     * Returns the planning metadata for the key, or empty if it is not registered.
     */
    Optional<BehaviorPlanningMetadata> getDescriptor(BehaviorKey key);

    /**
     * Returns the display metadata for the key, or empty if it is not registered.
     */
    Optional<BehaviorDisplayMetadata> getDisplayInfo(BehaviorKey key);

    /**
     * Creates a fresh behavior instance for the request's key, or returns empty if it is not registered.
     */
    Optional<IBehavior<BaseVillager>> createBehavior(BehaviorCreationRequest request);

    /**
     * Returns whether the key is registered.
     */
    boolean exists(BehaviorKey key);

    /**
     * Returns an unmodifiable list of all registered planning metadata, in no specified order.
     */
    List<BehaviorPlanningMetadata> getAllDescriptors();

}
