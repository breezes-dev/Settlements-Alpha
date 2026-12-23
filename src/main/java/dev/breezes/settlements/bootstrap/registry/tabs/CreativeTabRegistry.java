package dev.breezes.settlements.bootstrap.registry.tabs;

import dev.breezes.settlements.SettlementsMod;
import dev.breezes.settlements.bootstrap.registry.items.ItemRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class CreativeTabRegistry {

    public static final DeferredRegister<CreativeModeTab> REGISTRY = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SettlementsMod.MOD_ID);

    public static final Supplier<CreativeModeTab> SETTLEMENTS_TAB = REGISTRY.register("settlements", () -> CreativeModeTab.builder()
            .title(Component.translatable("creative_tab.settlements"))
            .icon(Items.EMERALD::getDefaultInstance)
            .displayItems(((parameters, output) -> {
                output.accept(ItemRegistry.BASE_VILLAGER_SPAWN_EGG.get());
                output.accept(ItemRegistry.ALCHEMICAL_SLIME_SPAWN_EGG.get());
                output.accept(ItemRegistry.TUFFIE_SPAWN_EGG.get());
                output.accept(ItemRegistry.VILLAGER_TOTEM.get());
                output.accept(ItemRegistry.CULTIVATION_LILY.get());
                output.accept(ItemRegistry.BALLISTA.get());
                output.accept(ItemRegistry.BALLISTA_BOLT.get());
            }))
            .build());

    public static void register(IEventBus eventBus) {
        REGISTRY.register(eventBus);
    }

}
