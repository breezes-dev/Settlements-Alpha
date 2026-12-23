package dev.breezes.settlements.bootstrap.registry.poi;

import dev.breezes.settlements.SettlementsMod;
import dev.breezes.settlements.bootstrap.registry.blocks.BlockRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

public final class PointOfInterestTypeRegistry {

    public static final DeferredRegister<PoiType> REGISTRY = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, SettlementsMod.MOD_ID);

    /**
     * A Tuffie carving at any stage. It has no tickets, so no villager can claim it as a bed or a job site.
     */
    public static final DeferredHolder<PoiType, PoiType> TUFFIE_CARVING = REGISTRY.register("tuffie_carving",
            () -> new PoiType(Set.copyOf(BlockRegistry.TUFFIE_CARVING.get().getStateDefinition().getPossibleStates()), 0, 1));

    public static void register(IEventBus eventBus) {
        REGISTRY.register(eventBus);
    }

}
