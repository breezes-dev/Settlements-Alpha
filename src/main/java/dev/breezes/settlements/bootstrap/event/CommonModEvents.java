package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.di.ClientComponent;
import dev.breezes.settlements.di.DaggerSettlementsComponent;
import dev.breezes.settlements.di.SettlementsComponent;
import dev.breezes.settlements.di.SettlementsDagger;
import dev.breezes.settlements.infrastructure.minecraft.entities.cats.SettlementsCat;
import dev.breezes.settlements.infrastructure.minecraft.entities.cuccos.CuccoEntity;
import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.entities.wolves.SettlementsWolf;
import lombok.CustomLog;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber
@CustomLog
public class CommonModEvents {

    // TODO: refactor this!!! ugly
    public static final List<Runnable> LOAD_COMPLETE_TASKS = new ArrayList<>();

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(EntityRegistry.BASE_VILLAGER.get(), BaseVillager.createCustomAttributes());
        event.put(EntityRegistry.SETTLEMENTS_CAT.get(), SettlementsCat.createAttributes().build());
        event.put(EntityRegistry.SETTLEMENTS_WOLF.get(), SettlementsWolf.createAttributes().build());
        event.put(EntityRegistry.CUCCO.get(), CuccoEntity.createAttributes().build());
        event.put(EntityRegistry.ALCHEMICAL_SLIME.get(), AlchemicalSlime.createAttributes().build());
        event.put(EntityRegistry.TUFFIE.get(), Tuffie.createAttributes().build());
        event.put(EntityRegistry.UNSAVED_ARMOR_STAND.get(), ArmorStand.createAttributes().build());
    }

    @SubscribeEvent
    public static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        // Register on-ground placement so SpawnPlacements.isSpawnPositionOk behaves correctly
        // for the VillageAnimalSpawner's positional check.
        event.register(EntityRegistry.SETTLEMENTS_WOLF.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Animal::checkAnimalSpawnRules, RegisterSpawnPlacementsEvent.Operation.OR);
    }

    @SubscribeEvent
    public static void onLoadComplete(@Nonnull FMLLoadCompleteEvent event) {
        log.debug("Running load complete tasks");
        LOAD_COMPLETE_TASKS.forEach(Runnable::run);

        // Config factories are populated during load-complete tasks, so the root
        // component must be created afterwards to observe the finalized startup state.
        SettlementsComponent component = DaggerSettlementsComponent.create();
        SettlementsDagger.initialize(component);
        registerReloadListeners(component);

        log.debug("Root dagger component initialized after load complete");

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientComponent clientComponent = component.clientComponentFactory().create();
            SettlementsDagger.initializeClient(clientComponent);
            log.debug("Client subcomponent initialized after root component");
        }

        log.info("Settlements initialized");
    }

    private static void registerReloadListeners(@Nonnull SettlementsComponent component) {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> {
            log.debug("Registering Dagger-managed data reload listeners");

            // These listeners must come from the root component because AddReloadListenerEvent
            // fires before the server subcomponent exists for a given world/session. Producers are
            // drained fully before post-listeners so validators always observe populated managers;
            // the Dagger multibinding means a newly added listener is wired here automatically.
            component.dataReloadListeners().forEach(event::addListener);
            component.postReloadListeners().forEach(event::addListener);
        });
    }

}
