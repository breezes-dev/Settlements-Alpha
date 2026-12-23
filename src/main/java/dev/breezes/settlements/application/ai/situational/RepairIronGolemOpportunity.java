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
     * Returns the closest sensed golem that needs repair when the villager can repair and has iron available, held or
     * bypassed, or null. When only the iron is missing, posts the villager's iron-ingot demand signal unless one is
     * already posted.
     */
    @Nullable
    static IronGolem findGolemToRepair(@Nonnull BaseVillager villager,
                                       @Nonnull RepairIronGolemConfig config,
                                       @Nonnull DemandSignalService demandSignals) {
        if (!REPAIR_PROFESSIONS.contains(villager.getProfession()) || !villager.hasSettlementsInventory()) {
            return null;
        }

        IronGolem golem = findClosestDamagedGolem(villager, config);
        if (golem == null) {
            return null;
        }

        if (villager.getSettlementsInventory().containsOrBypassed(Items.IRON_INGOT)) {
            return golem;
        }

        // Posting again would write the villager's saved requests at every probe
        if (!demandSignals.hasSignal(villager, IRON_INGOT_DEMAND_KEY)) {
            demandSignals.emit(villager, IRON_INGOT_DEMAND_KEY, IRON_INGOT_DESIRED_COUNT,
                    IRON_INGOT_PRIORITY_BOOST, null, IRON_INGOT_DEMAND_SOURCE, villager.level().getGameTime());
        }
        return null;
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
