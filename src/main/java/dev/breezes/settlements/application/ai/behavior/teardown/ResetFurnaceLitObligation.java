package dev.breezes.settlements.application.ai.behavior.teardown;

import dev.breezes.settlements.domain.world.blocks.BlockFlag;
import dev.breezes.settlements.infrastructure.minecraft.mixins.AbstractFurnaceBlockEntityInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nonnull;

/**
 * Makes a furnace that a behavior lit without fuel look lit only if it is really burning.
 *
 * @param furnaceBlockId the furnace type the behavior lit, such as a smoker. A different type at the same position is
 *                       left alone
 */
public record ResetFurnaceLitObligation(BlockPos pos,
                                        ResourceLocation furnaceBlockId) implements BlockTeardownObligation {

    @Override
    public boolean stillValid(@Nonnull ServerLevel level) {
        // Once the record is gone, the furnace may be lit for someone else
        return this.isRecorded(level) && this.isExpectedFurnace(level.getBlockState(this.pos));
    }

    @Override
    public void discharge(@Nonnull ServerLevel level) {
        BlockState currentState = level.getBlockState(this.pos);
        if (!this.isExpectedFurnace(currentState)
                || !(level.getBlockEntity(this.pos) instanceof AbstractFurnaceBlockEntity furnace)) {
            return;
        }

        // Vanilla updates the look only when the fire starts or stops, so a player's burning furnace would stay dark
        boolean burning = ((AbstractFurnaceBlockEntityInvoker) furnace).invokeIsLit();
        BlockState newState = currentState.setValue(AbstractFurnaceBlock.LIT, burning);
        level.setBlock(this.pos, newState, BlockFlag.of(BlockFlag.SEND_BLOCK_UPDATE, BlockFlag.SEND_CLIENT_UPDATE));
    }

    @Override
    public String describe() {
        return "reset whether " + this.furnaceBlockId + " at " + this.pos.toShortString() + " is lit";
    }

    private boolean isExpectedFurnace(BlockState state) {
        return state.is(BuiltInRegistries.BLOCK.get(this.furnaceBlockId));
    }

}
