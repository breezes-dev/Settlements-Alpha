package dev.breezes.settlements.application.settlement.founding;

import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.function.Predicate;

/**
 * The area around a bell that a settlement's founders must be in. Never loads chunks.
 */
@ServerSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SettlementFounderArea {

    /**
     * Returns whether the position is within founder range of the bell's center, including the boundary.
     */
    static boolean contains(@Nonnull BlockPos bell, @Nonnull Vec3 position) {
        return position.distanceToSqr(Vec3.atCenterOf(bell)) <= Mth.square((double) AcquirePoi.SCAN_RANGE);
    }

    /**
     * Returns whether all chunks in founder range and their entities are loaded and every unassigned adult there
     * without a meeting point is at a position where entities tick.
     */
    static boolean isReady(@Nonnull ServerLevel level, @Nonnull BlockPos bell) {
        if (!isLoaded(level, bell)) {
            return false;
        }

        // The far side of a newly loaded village can lie beyond ticking range, so adults there cannot take a bell yet
        List<BaseVillager> notCountable = unassignedVillagers(level, bell, villager -> !villager.isBaby()
                && villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT).isEmpty()
                && !level.isPositionEntityTicking(villager.blockPosition()));
        return notCountable.isEmpty();
    }

    /**
     * Returns the loaded, unassigned villagers in founder range that have the bell as their meeting point.
     */
    static List<BaseVillager> findFounders(@Nonnull ServerLevel level, @Nonnull BlockPos bell) {
        GlobalPos meetingPoint = GlobalPos.of(level.dimension(), bell);
        return unassignedVillagers(level, bell, villager ->
                villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT).filter(meetingPoint::equals).isPresent());
    }

    private static boolean isLoaded(ServerLevel level, BlockPos bell) {
        ChunkPos lowest = new ChunkPos(bell.offset(-AcquirePoi.SCAN_RANGE, 0, -AcquirePoi.SCAN_RANGE));
        ChunkPos highest = new ChunkPos(bell.offset(AcquirePoi.SCAN_RANGE, 0, AcquirePoi.SCAN_RANGE));
        return ChunkPos.rangeClosed(lowest, highest)
                .filter(chunk -> contains(bell, nearestPosition(chunk, bell)))
                // A chunk can load before its entities, and the scan skips any that linger after it unloads
                .allMatch(chunk -> level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null
                        && level.areEntitiesLoaded(chunk.toLong()));
    }

    private static Vec3 nearestPosition(ChunkPos chunk, BlockPos bell) {
        Vec3 center = Vec3.atCenterOf(bell);
        return new Vec3(Mth.clamp(center.x, chunk.getMinBlockX(), chunk.getMaxBlockX() + 1), center.y,
                Mth.clamp(center.z, chunk.getMinBlockZ(), chunk.getMaxBlockZ() + 1));
    }

    private static List<BaseVillager> unassignedVillagers(ServerLevel level,
                                                          BlockPos bell,
                                                          Predicate<BaseVillager> filter) {
        return level.getEntitiesOfClass(BaseVillager.class, new AABB(bell).inflate(AcquirePoi.SCAN_RANGE),
                villager -> villager.isAlive()
                        // A founding never takes another settlement's members
                        && !villager.hasData(AttachmentRegistry.SETTLEMENT_MEMBERSHIP)
                        && contains(bell, villager.position())
                        && filter.test(villager));
    }

}
