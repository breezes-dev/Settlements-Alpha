package dev.breezes.settlements.di.modules.server;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;
import dagger.multibindings.Multibinds;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.trading.PartnerScanner;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceGate;
import dev.breezes.settlements.application.ai.sensors.BlockResource;
import dev.breezes.settlements.application.ai.sensors.BlockResourceSensor;
import dev.breezes.settlements.application.ai.sensors.BlockResourceSensorConfig;
import dev.breezes.settlements.application.ai.sensors.DemandedGroundItemSensor;
import dev.breezes.settlements.application.ai.sensors.DemandedGroundItemSensorConfig;
import dev.breezes.settlements.application.ai.sensors.EntityPerceptionSensor;
import dev.breezes.settlements.application.ai.sensors.EntityPerceptionSensorConfig;
import dev.breezes.settlements.application.ai.sensors.NearbyHostilesSensor;
import dev.breezes.settlements.application.ai.sensors.PurchasableDemandedItemSensor;
import dev.breezes.settlements.application.ai.sensors.RetrievableProjectileSensor;
import dev.breezes.settlements.application.ai.sensors.RetrievableProjectileSensorConfig;
import dev.breezes.settlements.application.ai.sensors.WorldResourceIndex;
import dev.breezes.settlements.application.ai.trading.TradingConfig;
import dev.breezes.settlements.application.economy.demand.DemandEvaluator;
import dev.breezes.settlements.di.BaseLane;
import dev.breezes.settlements.di.CognitionScoped;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.di.catalog.VillagerSensorFactory;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.world.blocks.BlockMatchers;

import java.util.HashSet;
import java.util.Set;

@Module
public abstract class SensorCatalogModule {

    /**
     * Sensors that run whether the MONOLOGUE capability is on.
     */
    @Multibinds
    @BaseLane
    abstract Set<VillagerSensorFactory> baseVillagerSensorFactories();

    /**
     * Sensors that only make sense while the MONOLOGUE capability is on. The set is empty, and the
     * declaration is kept so the lane stays a wiring seam rather than something a future
     * cognition sensor has to re-introduce.
     */
    @Multibinds
    @CognitionScoped
    abstract Set<VillagerSensorFactory> cognitionVillagerSensorFactories();

    @Multibinds
    abstract Set<BlockResource> blockResources();

    @Provides
    @IntoSet
    @BaseLane
    static VillagerSensorFactory blockResourceSensor(BlockResourceSensorConfig config,
                                                     Set<BlockResource> resources,
                                                     WorldResourceIndex index) {
        return villager -> new BlockResourceSensor(config, resources, index);
    }

    @Provides
    @IntoSet
    @BaseLane
    static VillagerSensorFactory entityPerceptionSensor(EntityPerceptionSensorConfig config) {
        return villager -> new EntityPerceptionSensor(config);
    }

    @Provides
    @IntoSet
    @BaseLane
    static VillagerSensorFactory nearbyHostilesSensor() {
        return villager -> new NearbyHostilesSensor();
    }

    @Provides
    @IntoSet
    @BaseLane
    static VillagerSensorFactory demandedGroundItemSensor(DemandedGroundItemSensorConfig config, DemandEvaluator demandEvaluator) {
        return villager -> new DemandedGroundItemSensor(config, demandEvaluator);
    }

    @Provides
    @IntoSet
    @BaseLane
    static VillagerSensorFactory purchasableDemandedItemSensor(TradingConfig config, PartnerScanner partnerScanner) {
        return villager -> new PurchasableDemandedItemSensor(config, partnerScanner);
    }

    @Provides
    @IntoSet
    @BaseLane
    static VillagerSensorFactory retrievableProjectileSensor(RetrievableProjectileSensorConfig config) {
        return villager -> new RetrievableProjectileSensor(config);
    }

    /**
     * The effective sensor set {@link dev.breezes.settlements.application.ai.brain.VillagerBrain}
     * consumes — always the base lane, plus the cognition lane only when {@link InferenceGate} has
     * MONOLOGUE on. This is the sole unqualified {@code Set<VillagerSensorFactory>} binding; every consumer
     * injects it directly and never sees the {@link BaseLane}/{@link CognitionScoped} split.
     * <p>
     * The gate is fixed for the server session, so the merge result is the same for every villager's brain
     * initialization.
     */
    @Provides
    @ServerScope
    static Set<VillagerSensorFactory> villagerSensorFactories(@BaseLane Set<VillagerSensorFactory> baseFactories,
                                                              @CognitionScoped Set<VillagerSensorFactory> cognitionFactories,
                                                              InferenceGate inferenceGate) {
        if (!inferenceGate.isEnabled(InferenceCapability.MONOLOGUE)) {
            return baseFactories;
        }

        Set<VillagerSensorFactory> merged = new HashSet<>(baseFactories);
        merged.addAll(cognitionFactories);
        return Set.copyOf(merged);
    }

    @Provides
    @IntoSet
    static BlockResource ripePumpkin() {
        return new BlockResource(BlockMatchers.HARVESTABLE_PUMPKIN, MemoryTypeRegistry.RIPE_PUMPKIN_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource ripeMelon() {
        return new BlockResource(BlockMatchers.HARVESTABLE_MELON, MemoryTypeRegistry.RIPE_MELON_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource ripeSweetBerryBush() {
        return new BlockResource(BlockMatchers.RIPE_SWEET_BERRY_BUSH, MemoryTypeRegistry.RIPE_SWEET_BERRY_BUSH_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource ripeCrop() {
        return new BlockResource(BlockMatchers.RIPE_CROP, MemoryTypeRegistry.RIPE_CROP_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource netherWartFarm() {
        return new BlockResource(BlockMatchers.HARVESTABLE_NETHER_WART, MemoryTypeRegistry.NETHER_WART_FARM_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource harvestableSugarcane() {
        return new BlockResource(BlockMatchers.HARVESTABLE_SUGARCANE, MemoryTypeRegistry.HARVESTABLE_SUGARCANE_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource fullHive() {
        return new BlockResource(BlockMatchers.FULL_HIVE, MemoryTypeRegistry.FULL_HIVE_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource ore() {
        return new BlockResource(BlockMatchers.HARVESTABLE_ORE, MemoryTypeRegistry.ORE_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource gravel() {
        return new BlockResource(BlockMatchers.LOOSE_GRAVEL, MemoryTypeRegistry.GRAVEL_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource sand() {
        return new BlockResource(BlockMatchers.LOOSE_SAND, MemoryTypeRegistry.SAND_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource scavengeableFlora() {
        return new BlockResource(BlockMatchers.SCAVENGEABLE_FLORA, MemoryTypeRegistry.SCAVENGEABLE_FLORA_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource anvil() {
        return new BlockResource(BlockMatchers.ANVIL, MemoryTypeRegistry.ANVIL_SITES);
    }

    @Provides
    @IntoSet
    static BlockResource ballista() {
        return new BlockResource(BlockMatchers.BALLISTA, MemoryTypeRegistry.BALLISTA_SITES);
    }

    // Cultivation lilies are discovered by the dedicated CultivationSiteSensor (block-entity scan at a
    // larger range), not the generic block-resource sensor — so there is no BlockResource entry here.

}
