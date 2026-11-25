package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.RepairIronGolemBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.RepairIronGolemConfig;
import dev.breezes.settlements.application.economy.demand.DemandSignalService;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.perception.PerceivedEntities;
import dev.breezes.settlements.domain.ai.perception.SensedEntity;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.inventory.VillagerInventory;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * Discovery and failed-attempt cadence shared by the peacetime and pre-raid repair rules.
 * <p>
 * The repair rules own the whole iron-ingot demand signal, since signals are keyed by item alone: discovery posts it
 * when a golem needs repair and the villager lacks iron, and removes it once iron is available.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RepairIronGolemOpportunity {

    // TODO: replace with a golem-repair skill that these professions grant and other villagers can learn over time
    private static final Set<VillagerProfessionKey> REPAIR_PROFESSIONS = Set.of(
            VillagerProfessionKey.ARMORER,
            VillagerProfessionKey.TOOLSMITH,
            VillagerProfessionKey.WEAPONSMITH);

    private static final ItemMatch IRON_INGOT_DEMAND_KEY = new ItemMatch.ItemRef(ResourceLocation.withDefaultNamespace("iron_ingot"));
    private static final int IRON_INGOT_DESIRED_COUNT = 1;
    private static final int IRON_INGOT_PRIORITY_BOOST = 50;
    private static final String IRON_INGOT_DEMAND_SOURCE = "RepairIronGolemRules";

    private static final ClockTicks FAILED_ATTEMPT_RETRY = ClockTicks.seconds(10);

    static final SituationalCadence CADENCE = SituationalCadence.throttledAfterFailedAttempts(
            BehaviorKey.REPAIR_IRON_GOLEM, ClockTicksRange.of(FAILED_ATTEMPT_RETRY));

    /**
     * The write the iron-ingot demand signal needs for the villager's current situation.
     */
    enum IronDemandAction {
        NONE,
        POST,
        REMOVE
    }

    /**
     * Returns the iron-ingot demand write for the situation: remove the signal once iron is available, and post it only
     * when a golem needs repair and the villager lacks iron.
     */
    static IronDemandAction decideIronDemandAction(boolean ironAvailable, boolean golemFound, boolean signalPresent) {
        if (ironAvailable) {
            return signalPresent ? IronDemandAction.REMOVE : IronDemandAction.NONE;
        }
        return golemFound && !signalPresent ? IronDemandAction.POST : IronDemandAction.NONE;
    }

    /**
     * Returns the closest sensed golem that needs repair when the villager can repair and has iron available, held or
     * bypassed, or null. Reconciles the villager's iron-ingot demand signal with the situation, found golem or not.
     */
    @Nullable
    static IronGolem findGolemToRepair(@Nonnull BaseVillager villager,
                                       @Nonnull RepairIronGolemConfig config,
                                       @Nonnull DemandSignalService demandSignals) {
        if (!REPAIR_PROFESSIONS.contains(villager.getProfession()) || !villager.hasSettlementsInventory()) {
            return null;
        }

        VillagerInventory inventory = villager.getSettlementsInventory();
        boolean ironAvailable = inventory.containsOrBypassed(Items.IRON_INGOT);
        IronGolem golem = findClosestDamagedGolem(villager, config);
        boolean signalPresent = demandSignals.hasSignal(villager, IRON_INGOT_DEMAND_KEY);

        switch (decideIronDemandAction(ironAvailable, golem != null, signalPresent)) {
            case POST -> demandSignals.emit(villager, IRON_INGOT_DEMAND_KEY, IRON_INGOT_DESIRED_COUNT,
                    IRON_INGOT_PRIORITY_BOOST, null, IRON_INGOT_DEMAND_SOURCE, villager.level().getGameTime());
            case REMOVE -> demandSignals.remove(villager, IRON_INGOT_DEMAND_KEY);
            case NONE -> {
            }
        }
        return ironAvailable ? golem : null;
    }

    @Nullable
    private static IronGolem findClosestDamagedGolem(@Nonnull BaseVillager villager, @Nonnull RepairIronGolemConfig config) {
        List<SensedEntity> sensedEntities = villager.getSettlementsBrain()
                .getMemory(MemoryTypeRegistry.NEARBY_SENSED_ENTITIES)
                .orElse(PerceivedEntities.empty())
                .entities();
        IronGolem closestGolem = null;
        double closestDistanceSquared = Double.POSITIVE_INFINITY;
        // The perception snapshot can outlive movement by either entity, so measure the current distance.
        for (int index = 0; index < sensedEntities.size(); index++) {
            if (sensedEntities.get(index).entity() instanceof IronGolem golem
                    && golem.level() == villager.level()
                    && RepairIronGolemBehavior.needsRepair(golem, config)) {
                double distanceSquared = villager.distanceToSqr(golem);
                if (distanceSquared < closestDistanceSquared) {
                    closestGolem = golem;
                    closestDistanceSquared = distanceSquared;
                }
            }
        }
        return closestGolem;
    }

}
