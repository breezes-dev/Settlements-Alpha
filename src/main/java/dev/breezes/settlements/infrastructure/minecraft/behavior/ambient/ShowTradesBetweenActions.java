package dev.breezes.settlements.infrastructure.minecraft.behavior.ambient;

import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;

/**
 * Holds up a villager's trades to the player it is looking at while no foreground action runs.
 * <p>
 * Ends when an action starts, and leaves whatever the action put in the villager's main hand.
 */
public final class ShowTradesBetweenActions extends ShowTradesToPlayer {

    /**
     * What this behavior last left in the main hand. Any other stack found there was put there by something else.
     */
    private ItemStack displayedItem = ItemStack.EMPTY;

    public ShowTradesBetweenActions(int minDuration, int maxDuration) {
        super(minDuration, maxDuration);
    }

    @Override
    public boolean checkExtraStartConditions(@Nonnull ServerLevel level, @Nonnull Villager villager) {
        return !villager.getBrain().hasMemoryValue(MemoryTypeRegistry.FOREGROUND_ACTION_ACTIVE.getModuleType())
                && super.checkExtraStartConditions(level, villager);
    }

    @Override
    public void tick(@Nonnull ServerLevel level, @Nonnull Villager villager, long gameTime) {
        super.tick(level, villager, gameTime);
        this.displayedItem = villager.getMainHandItem();
    }

    @Override
    public void stop(@Nonnull ServerLevel level, @Nonnull Villager villager, long gameTime) {
        ItemStack heldItem = villager.getMainHandItem();
        super.stop(level, villager, gameTime);

        // Stopping empties the hand, and the action that ended the display can already have taken its item out
        if (heldItem != this.displayedItem) {
            villager.setItemInHand(InteractionHand.MAIN_HAND, heldItem);
        }
        this.displayedItem = ItemStack.EMPTY;
    }

}
