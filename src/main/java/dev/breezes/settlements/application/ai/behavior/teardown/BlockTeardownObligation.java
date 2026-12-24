package dev.breezes.settlements.application.ai.behavior.teardown;

import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A temporary block change recorded in the block's own chunk. The chunk saves the block and its record together.
 */
public sealed interface BlockTeardownObligation extends TeardownObligation
        permits ResetFurnaceLitObligation, RestoreBlockObligation {

    BlockPos pos();

    @Override
    default BlockPos targetPos() {
        return this.pos();
    }

    /**
     * Writes the record to the block's chunk, loading it if necessary. Write it in the same tick as the change because
     * the chunk can be saved between ticks.
     */
    @Override
    default void writeRecord(@Nonnull ServerLevel level) {
        LevelChunk chunk = level.getChunkAt(this.pos());
        List<BlockTeardownObligation> records = copyRecordsOf(chunk);
        // Two runs with the same change share one record so the block is restored only once
        if (records.contains(this)) {
            return;
        }

        records.add(this);
        // Writing through the chunk marks it for saving even if the block itself needs no further changes
        chunk.setData(AttachmentRegistry.BLOCK_TEARDOWN_RECORDS, List.copyOf(records));
    }

    /**
     * Erases the matching record without loading the chunk. An unloaded chunk keeps its record for recovery.
     */
    @Override
    default void eraseRecord(@Nonnull ServerLevel level) {
        LevelChunk chunk = this.findLoadedChunk(level);
        if (chunk == null) {
            return;
        }

        List<BlockTeardownObligation> records = copyRecordsOf(chunk);
        if (!records.remove(this)) {
            return;
        }

        if (records.isEmpty()) {
            chunk.removeData(AttachmentRegistry.BLOCK_TEARDOWN_RECORDS);
        } else {
            chunk.setData(AttachmentRegistry.BLOCK_TEARDOWN_RECORDS, List.copyOf(records));
        }
    }

    /**
     * Returns whether the block's chunk is loaded and holds this record.
     */
    default boolean isRecorded(@Nonnull ServerLevel level) {
        LevelChunk chunk = this.findLoadedChunk(level);
        return chunk != null && copyRecordsOf(chunk).contains(this);
    }

    @Nullable
    private LevelChunk findLoadedChunk(ServerLevel level) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(this.pos().getX()),
                SectionPos.blockToSectionCoord(this.pos().getZ()));
    }

    private static List<BlockTeardownObligation> copyRecordsOf(LevelChunk chunk) {
        List<BlockTeardownObligation> records = chunk.getExistingDataOrNull(AttachmentRegistry.BLOCK_TEARDOWN_RECORDS);
        if (records == null) {
            return new ArrayList<>();
        }

        return new ArrayList<>(records);
    }

}
