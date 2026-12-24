package dev.breezes.settlements.infrastructure.minecraft.behavior.home;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.Tickable;
import lombok.AccessLevel;
import lombok.CustomLog;
import lombok.NoArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Forgets a home whose bed is gone, and frees a home bed that is marked occupied with nobody sleeping in it.
 * Both are checked periodically while the villager is near the bed, and the second only while it is awake.
 * It leaves a bed with a sleeper alone, whoever sleeps in it, a player included, and never releases a ticket.
 * <p>
 * This is vanilla's ValidateNearbyPoi for HOME with a different occupied-bed branch. Vanilla's releases the bed's only
 * ticket while the sleeper still claims the bed, so the bed reads vacant to the next homeless villager; and it runs on
 * every tick near the bed, so it would act on a contested bed before {@link BedCompetitorScan} does. Bed contests
 * belong to that scan.
 */
@CustomLog(topic = "behavior")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ValidateNearbyHome {

    // Mirrors vanilla ValidateNearbyPoi's MAX_DISTANCE.
    private static final double MAX_DISTANCE = 16.0D;

    private static final ClockTicks CHECK_INTERVAL = ClockTicks.seconds(1);

    /**
     * Creates the check for one brain. The instance holds that villager's check cadence, so it must not be shared.
     */
    public static BehaviorControl<LivingEntity> create() {
        Tickable cadence = Tickable.staggered(CHECK_INTERVAL);
        return BehaviorBuilder.create(instance -> instance.group(instance.present(MemoryModuleType.HOME))
                .apply(instance, homeMemory -> (level, entity, gameTime) -> {
                    if (!cadence.tickCheckAndReset(1)) {
                        return false;
                    }

                    GlobalPos home = instance.get(homeMemory);
                    if (level.dimension() != home.dimension() || !home.pos().closerToCenterThan(entity.position(), MAX_DISTANCE)) {
                        return false;
                    }

                    // The dimension check makes this level the Home's own, so vanilla's lookup of the Home's level, and
                    // its branch for a missing one, reduce to this level's POI manager
                    if (!level.getPoiManager().exists(home.pos(), poiType -> poiType.is(PoiTypes.HOME))) {
                        homeMemory.erase();
                    } else if (!entity.isSleeping()) {
                        freeBedWithoutSleeper(level, home.pos(), entity);
                    }

                    return true;
                }));
    }

    /**
     * Marks the bed unoccupied if it is marked occupied and nobody sleeps in it.
     * Does nothing until the entities in the bed's chunk have loaded.
     */
    private static void freeBedWithoutSleeper(ServerLevel level, BlockPos bed, LivingEntity claimant) {
        BlockState state = level.getBlockState(bed);
        if (!state.is(BlockTags.BEDS) || !state.getValue(BedBlock.OCCUPIED)) {
            return;
        }

        // Entities load after their chunk's blocks, so until then a bed with a sleeper looks empty
        if (!level.areEntitiesLoaded(ChunkPos.asLong(bed))) {
            return;
        }

        // The world saves blocks more often than entities, so a crash can keep the mark and lose the sleeper that set it
        // The box is wider than the bed because a pushed sleeper stays asleep up to about a block away
        boolean hasSleeper = !level.getEntitiesOfClass(LivingEntity.class, new AABB(bed).inflate(1),
                sleeper -> sleeper.getSleepingPos().filter(bed::equals).isPresent()).isEmpty();
        if (hasSleeper) {
            return;
        }

        state.setBedOccupied(level, bed, claimant, false);
        log.debug("Bed {} in {}: freed for villager {}, marked occupied with nobody sleeping in it",
                bed, level.dimension().location(), claimant.getUUID());
    }

}
