package dev.breezes.settlements.application.ai.behavior.teardown;

import dev.breezes.settlements.domain.world.blocks.BlockFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nonnull;

/**
 * Restores a block that a behavior replaced with a different block.
 *
 * @param restoreBlockId the block to put back, in its default state
 * @param ownedBlockId   the block type placed by the behavior. A different type at the same position is left alone
 */
public record RestoreBlockObligation(BlockPos pos,
                                     ResourceLocation restoreBlockId,
                                     ResourceLocation ownedBlockId) implements BlockTeardownObligation {

    @Override
    public boolean stillValid(@Nonnull ServerLevel level) {
        // Once the record is gone, even a matching block may belong to someone else
        if (!this.isRecorded(level)) {
            return false;
        }

        Block owned = resolveBlock(this.ownedBlockId);
        BlockState current = level.getBlockState(this.pos);
        return current.is(owned);
    }

    @Override
    public void discharge(@Nonnull ServerLevel level) {
        Block owned = resolveBlock(this.ownedBlockId);
        BlockState current = level.getBlockState(this.pos);
        if (!current.is(owned)) {
            return;
        }

        Block restore = resolveBlock(this.restoreBlockId);
        level.setBlock(this.pos, restore.defaultBlockState(), BlockFlag.of(BlockFlag.SEND_BLOCK_UPDATE, BlockFlag.SEND_CLIENT_UPDATE));
    }

    @Override
    public String describe() {
        return "restore block " + this.restoreBlockId + " (owned: " + this.ownedBlockId + ") at " + this.pos.toShortString();
    }

    private static Block resolveBlock(@Nonnull ResourceLocation id) {
        return BuiltInRegistries.BLOCK.get(id);
    }

}
