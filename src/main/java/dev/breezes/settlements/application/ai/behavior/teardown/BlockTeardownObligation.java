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
        LevelChunk chunk = findLoadedChunk(level, this.pos());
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
        LevelChunk chunk = findLoadedChunk(level, this.pos());
        return chunk != null && copyRecordsOf(chunk).contains(this);
    }

    /**
     * Returns whether any temporary change to the block at this position still has to be undone.
     * Returns false if its chunk is not loaded.
     */
    static boolean hasRecordAt(@Nonnull ServerLevel level, @Nonnull BlockPos pos) {
        LevelChunk chunk = findLoadedChunk(level, pos);
        return chunk != null && copyRecordsOf(chunk).stream().anyMatch(record -> record.pos().equals(pos));
    }

    @Nullable
    private static LevelChunk findLoadedChunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
    }

    private static List<BlockTeardownObligation> copyRecordsOf(LevelChunk chunk) {
        List<BlockTeardownObligation> records = chunk.getExistingDataOrNull(AttachmentRegistry.BLOCK_TEARDOWN_RECORDS);
        if (records == null) {
            return new ArrayList<>();
        }

        return new ArrayList<>(records);
    }

}
