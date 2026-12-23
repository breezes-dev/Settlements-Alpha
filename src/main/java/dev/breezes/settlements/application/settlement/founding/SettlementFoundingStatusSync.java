package dev.breezes.settlements.application.settlement.founding;

import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.generation.model.geometry.BlockPosition;
import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingStatus;
import dev.breezes.settlements.infrastructure.minecraft.worldgen.BlockPositionConverter;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Server-thread synchronization of founding status for bells in watched chunks. Never loads chunks.
 */
@ServerSide
@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class SettlementFoundingStatusSync {

    /**
     * The latest founding statuses by level and chunk, including those for temporarily unavailable chunks.
     * Empty chunks and levels have no entry.
     */
    private final Map<ServerLevel, Map<ChunkPos, Map<BlockPos, SettlementFoundingStatus>>> shownByLevel =
            new IdentityHashMap<>();

    /**
     * Replaces the level's founding statuses and updates changed attachments on available chunks.
     *
     * @param statuses the complete set of statuses keyed by bell position, omitting bells to clear
     */
    public void show(@Nonnull ServerLevel level, @Nonnull Map<BlockPosition, SettlementFoundingStatus> statuses) {
        Map<ChunkPos, Map<BlockPos, SettlementFoundingStatus>> shown = statuses.entrySet().stream()
                .collect(Collectors.groupingBy(
                        status -> new ChunkPos(BlockPositionConverter.toMinecraft(status.getKey())),
                        Collectors.toUnmodifiableMap(status -> BlockPositionConverter.toMinecraft(status.getKey()),
                                Map.Entry::getValue)));
        Map<ChunkPos, Map<BlockPos, SettlementFoundingStatus>> previous = shown.isEmpty()
                ? this.shownByLevel.remove(level)
                : this.shownByLevel.put(level, shown);

        shown.forEach((position, chunkStatuses) -> writeIfReachable(level, position, chunkStatuses));
        if (previous == null) {
            return;
        }
        for (ChunkPos position : previous.keySet()) {
            if (!shown.containsKey(position)) {
                writeIfReachable(level, position, null);
            }
        }
    }

    /**
     * Updates or removes a chunk's attachment to reflect changes made while the chunk was unavailable.
     */
    public void reconcile(@Nonnull ServerLevel level, @Nonnull LevelChunk chunk) {
        Map<ChunkPos, Map<BlockPos, SettlementFoundingStatus>> shown = this.shownByLevel.get(level);
        write(chunk, shown == null ? null : shown.get(chunk.getPos()));
    }

    /**
     * Discards the level's cached statuses without touching its chunks.
     */
    public void forgetLevel(@Nonnull ServerLevel level) {
        this.shownByLevel.remove(level);
    }

    private static void writeIfReachable(ServerLevel level,
                                         ChunkPos position,
                                         @Nullable Map<BlockPos, SettlementFoundingStatus> statuses) {
        // Watched chunks are already loaded, so updates to other chunks can wait until the next watch
        LevelChunk chunk = level.getChunkSource().getChunkNow(position.x, position.z);
        if (chunk != null) {
            write(chunk, statuses);
        }
    }

    private static void write(LevelChunk chunk, @Nullable Map<BlockPos, SettlementFoundingStatus> statuses) {
        Map<BlockPos, SettlementFoundingStatus> current = chunk
                .getExistingData(AttachmentRegistry.SETTLEMENT_FOUNDING_STATUS)
                .orElse(null);
        // Rewriting an unchanged attachment would send a redundant update to players tracking the chunk
        if (statuses == null ? current == null : statuses.equals(current)) {
            return;
        }

        // Direct holder writes preserve sync without marking the chunk unsaved for this transient value
        if (statuses == null) {
            chunk.getAttachmentHolder().removeData(AttachmentRegistry.SETTLEMENT_FOUNDING_STATUS.get());
        } else {
            chunk.getAttachmentHolder().setData(AttachmentRegistry.SETTLEMENT_FOUNDING_STATUS.get(), statuses);
        }
    }

}
