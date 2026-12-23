package dev.breezes.settlements.bootstrap.registry.items;

import dev.breezes.settlements.SettlementsMod;
import dev.breezes.settlements.bootstrap.registry.blocks.BlockRegistry;
import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.infrastructure.minecraft.blocks.cultivation.CultivationLilyItem;
import dev.breezes.settlements.infrastructure.minecraft.items.VillagerTotemItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ItemRegistry {

    public static final DeferredRegister<Item> REGISTRY = DeferredRegister.create(BuiltInRegistries.ITEM, SettlementsMod.MOD_ID);

    public static final DeferredHolder<Item, SpawnEggItem> BASE_VILLAGER_SPAWN_EGG = REGISTRY.register("base_villager_spawn_egg",
            () -> new DeferredSpawnEggItem(EntityRegistry.BASE_VILLAGER, 0x6B4030, 0xD49575, new Item.Properties()));

    public static final DeferredHolder<Item, SpawnEggItem> ALCHEMICAL_SLIME_SPAWN_EGG = REGISTRY.register("alchemical_slime_spawn_egg",
            () -> new DeferredSpawnEggItem(EntityRegistry.ALCHEMICAL_SLIME, 0x9153D6, 0xB77FEE, new Item.Properties()));

    // The grays of vanilla tuff and polished tuff
    public static final DeferredHolder<Item, SpawnEggItem> TUFFIE_SPAWN_EGG = REGISTRY.register("tuffie_spawn_egg",
            () -> new DeferredSpawnEggItem(EntityRegistry.TUFFIE, 0x6C6D66, 0x8C8D85, new Item.Properties()));

    public static final DeferredHolder<Item, Item> VILLAGER_FISHING_ROD = REGISTRY.register("villager_fishing_rod",
            () -> new Item(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> HAMMER = REGISTRY.register("hammer",
            () -> new Item(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> CHISEL = REGISTRY.register("chisel",
            () -> new Item(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> VILLAGER_TOTEM = REGISTRY.register("villager_totem",
            () -> new VillagerTotemItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, CultivationLilyItem> CULTIVATION_LILY = REGISTRY.register("cultivation_lily",
            () -> new CultivationLilyItem(BlockRegistry.CULTIVATION_LILY.get(), new Item.Properties().stacksTo(16)));

    public static final DeferredHolder<Item, BlockItem> BALLISTA = REGISTRY.register("ballista",
            () -> new BlockItem(BlockRegistry.BALLISTA.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> BALLISTA_BOLT = REGISTRY.register("ballista_bolt",
            () -> new Item(new Item.Properties()));

    public static void register(IEventBus eventBus) {
        REGISTRY.register(eventBus);
    }

}
