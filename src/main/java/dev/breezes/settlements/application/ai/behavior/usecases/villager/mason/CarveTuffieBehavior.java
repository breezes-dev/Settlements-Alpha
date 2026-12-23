package dev.breezes.settlements.application.ai.behavior.usecases.villager.mason;

import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.workflow.staged.StagedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.look.LookState;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorOutcome;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.TargetState;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.Targetable;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.BehaviorStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.SequencedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StageKey;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StepResult;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.TimeBasedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.NavigateToTargetStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.StayCloseStep;
import dev.breezes.settlements.bootstrap.registry.blocks.BlockRegistry;
import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.bootstrap.registry.items.ItemRegistry;
import dev.breezes.settlements.bootstrap.registry.poi.PointOfInterestTypeRegistry;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.animal.golem.TuffieBodyState;
import dev.breezes.settlements.domain.animal.golem.TuffieCarvingSiteRanking;
import dev.breezes.settlements.domain.animation.AnimationArchetype;
import dev.breezes.settlements.domain.animation.CarveAnimations;
import dev.breezes.settlements.domain.animation.InteractAnimations;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.inventory.VillagerInventory;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.blocks.BlockFlag;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.blocks.TuffieCarvingBlock;
import dev.breezes.settlements.infrastructure.minecraft.blocks.TuffieCarvingStage;
import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPetBonds;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.CustomLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A mason's work session that starts or continues a Tuffie carving and cuts at most one stage. Each placement or
 * cut takes effect in a single tick, so an interruption leaves no partial stage.
 */
@CustomLog(topic = "behavior")
public class CarveTuffieBehavior extends VillagerStateMachineBehavior {

    private static final int CARVING_SEARCH_RADIUS = 32;
    // Limit how many carvings or new sites are tried because each one costs path searches on the server thread
    private static final int MAX_REACHABILITY_CANDIDATES = 3;

    // The chisel reaches the stone from near the center of the adjacent block
    private static final double SETTLED_DISTANCE_SQUARED = 0.1 * 0.1;

    private static final int STRIKES_PER_CUT = 12;

    private static final ItemMatch CARVING_STONES = new ItemMatch.TagRef(Tags.Items.STONES);
    private static final BlockParticleOption TUFF_PARTICLES = new BlockParticleOption(ParticleTypes.BLOCK,
            Blocks.TUFF.defaultBlockState());

    private enum CarveStage implements StageKey {
        PICK,
        PLACE,
        CARVE,
        BIRTH,
        END;
    }

    private final CarveTuffieConfig config;
    private final ICondition<BaseVillager> stoneHeldOrDemanded;

    /**
     * The selected site and work side, or null if none was found or the run has stopped. A failed stone check
     * leaves the site selected.
     */
    @Nullable
    private CarvingWork work;
    /**
     * The block state the run found or last set. A mismatch ends the run. Null when no work is selected, while
     * placement is pending, or after the Tuffie replaces the figure.
     */
    @Nullable
    private BlockState expectedCarvingState;

    public CarveTuffieBehavior(CarveTuffieConfig config, BehaviorSupport support) {
        super(log, support, config.experienceReward());

        this.config = config;
        this.stoneHeldOrDemanded = support.getDemandSignalService()
                .requireItem(CARVING_STONES, config.stoneCost(), 50, this.getClass().getSimpleName());
        this.work = null;
        this.expectedCarvingState = null;

        this.preconditions.add(ICondition.named("CarvingToCarryOnOrStart", this::selectCarvingWork));

        this.initializeStateMachine(this.createControlStep(), CarveStage.END);
    }

    private StagedStep<BaseVillager> createControlStep() {
        BehaviorStep<BaseVillager> lookAtWork = TimeBasedStep.<BaseVillager>builder()
                .name("CarveTuffieBehavior.lookAtWork")
                .withTickable(ClockTicks.seconds(1).asTickable())
                .build();
        BehaviorStep<BaseVillager> watchTuffieWake = TimeBasedStep.<BaseVillager>builder()
                .name("CarveTuffieBehavior.watchTuffieWake")
                .withTickable(TuffieBodyState.AWAKENING_DURATION.asTickable())
                .build();
        return StagedStep.<BaseVillager>builder()
                .name("CarveTuffieBehavior")
                .initialStage(CarveStage.PICK)
                .stageStepMap(Map.of(
                        CarveStage.PICK, this::pickWork,
                        CarveStage.PLACE, this.atWorkSpot("place", List.of(this.createPlaceStep())),
                        CarveStage.CARVE, this.atWorkSpot("carve",
                                List.of(this.createCutStep("cut", this::finishCut), lookAtWork)),
                        CarveStage.BIRTH, this.atWorkSpot("birth",
                                List.of(this.createCutStep("cutFace", this::bringFigureToLife), watchTuffieWake))))
                .nextStage(CarveStage.END)
                .onEnd(context -> StepResult.noOp())
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager entity,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        if (this.work == null) {
            this.requestStop("No carving work picked");
            return;
        }

        context.setState(BehaviorStateType.TARGET,
                TargetState.of(Targetable.fromLocation(Location.of(this.work.workSpot(), world).center(true))));
        context.setState(BehaviorStateType.LOOK_TARGET,
                LookState.ofLocation(Location.of(this.work.carvingPos(), world)));
    }

    @Override
    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull BaseVillager entity,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        // A block read in an unloaded chunk would load it
        if (this.work == null || !world.isLoaded(this.work.carvingPos())) {
            return false;
        }
        if (this.expectedCarvingState == null
                || world.getBlockState(this.work.carvingPos()) == this.expectedCarvingState) {
            return true;
        }

        // A broken or rotated carving invalidates the cut, as does another mason finishing it first
        context.reportAttemptFailed();
        return false;
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.getNavigationManager().stop();
        villager.clearHeldItem();
        villager.clearOffhandItem();
        villager.setMotion(AnimationArchetype.NONE);

        this.work = null;
        this.expectedCarvingState = null;
    }

    /**
     * Returns whether the search selected work the mason can start. Each search replaces the previous selection
     * and centers on the job site in this dimension, or on the mason if it has no such job site.
     * <p>
     * Checks reachability for up to {@link #MAX_REACHABILITY_CANDIDATES} eligible loaded carvings, nearest first.
     * Only a mason with room for another Tuffie may finish a figure or start a new carving. The search considers
     * a new outdoor site only if no carving is in range. If the site is reachable but the mason is short of stone,
     * the search sets the full cost as the stock target and returns false. Bypassing inventory requirements skips
     * the stone check and posts no request.
     * <p>
     * Returns false for a null villager or a villager outside a server level.
     */
    private boolean selectCarvingWork(@Nullable BaseVillager villager) {
        this.work = null;
        this.expectedCarvingState = null;
        if (villager == null || !(villager.level() instanceof ServerLevel level)) {
            return false;
        }

        BlockPos searchCenter = villager.getBrain()
                .getMemory(MemoryModuleType.JOB_SITE)
                .filter(jobSite -> jobSite.dimension() == level.dimension())
                .map(GlobalPos::pos)
                .orElse(villager.blockPosition());
        List<BlockPos> carvingsByDistance = level.getPoiManager()
                .getInRange(poiType -> poiType.is(PointOfInterestTypeRegistry.TUFFIE_CARVING.getKey()), searchCenter,
                        CARVING_SEARCH_RADIUS, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .sorted(Comparator.comparingDouble(pos -> pos.distSqr(searchCenter)))
                .toList();
        if (!carvingsByDistance.isEmpty()) {
            // Even an unloaded carving or one this mason cannot cut rules out starting a second one nearby
            Optional<CarvingWork> carriedOn = findFirstReachable(villager, level, carvingsByDistance.stream()
                    .map(carvingPos -> this.findWorkOnCarving(level, villager, carvingPos))
                    .filter(workOnSides -> !workOnSides.isEmpty())
                    .limit(MAX_REACHABILITY_CANDIDATES)
                    // Every side is tried, since a carving no mason can reach would block new ones for good
                    .flatMap(List::stream));
            carriedOn.ifPresent(found -> {
                this.work = found;
                this.expectedCarvingState = level.getBlockState(found.carvingPos());
            });
            return carriedOn.isPresent();
        }

        // The stone is checked last, so a mason asks for stone only for a carving it would start
        return this.hasRoomForAnotherTuffie(level, villager)
                && this.selectSiteForNewCarving(level, villager, searchCenter)
                && this.stoneHeldOrDemanded.test(villager);
    }

    private boolean hasRoomForAnotherTuffie(@Nonnull ServerLevel level, @Nonnull BaseVillager mason) {
        int limit = this.config.expertiseTuffieLimit().getOrDefault(mason.getExpertise().getConfigName(), 0);
        return VillagerPetBonds.hasRoomForAnotherPet(level, mason, EntityRegistry.TUFFIE.get(), limit);
    }

    private boolean selectSiteForNewCarving(@Nonnull ServerLevel level,
                                            @Nonnull BaseVillager mason,
                                            @Nonnull BlockPos searchCenter) {
        Optional<CarvingWork> newCarving = findFirstReachable(mason, level,
                TuffieCarvingSiteRanking.sitesBestFirst().stream()
                        .map(site -> findWorkAtSite(level, searchCenter, site))
                        .flatMap(Optional::stream)
                        .limit(MAX_REACHABILITY_CANDIDATES));
        newCarving.ifPresent(found -> this.work = found);
        return newCarving.isPresent();
    }

    /**
     * The first candidate whose work spot the mason can reach, or empty if there is none.
     */
    private static Optional<CarvingWork> findFirstReachable(@Nonnull BaseVillager mason,
                                                            @Nonnull ServerLevel level,
                                                            @Nonnull Stream<CarvingWork> candidates) {
        return candidates
                .filter(candidate -> mason.getNavigationManager().canReach(Location.of(candidate.workSpot(), level), 0))
                .findFirst();
    }

    /**
     * Work on the carving from each side a mason can stand on, starting at the front. Empty if the area is unloaded,
     * the block has no stage this mason may cut, or there is nowhere to stand.
     */
    private List<CarvingWork> findWorkOnCarving(@Nonnull ServerLevel level,
                                                @Nonnull BaseVillager mason,
                                                @Nonnull BlockPos carvingPos) {
        // Checking a work side can load a neighboring chunk even when the carving itself is loaded
        if (!level.isAreaLoaded(carvingPos, 1)) {
            return List.of();
        }

        BlockState carving = level.getBlockState(carvingPos);
        if (!carving.is(BlockRegistry.TUFFIE_CARVING.get())) {
            return List.of();
        }
        // Any mason may cut an earlier stage, but whoever cuts the figure's face owns the Tuffie
        if (isFinishedFigure(carving) && !this.hasRoomForAnotherTuffie(level, mason)) {
            return List.of();
        }

        Direction front = carving.getValue(TuffieCarvingBlock.FACING);
        return Stream.of(front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite())
                .filter(side -> isStandable(level, carvingPos.relative(side)))
                .map(side -> new CarvingWork(carvingPos, side))
                .toList();
    }

    /**
     * Whether only the face is left to cut.
     *
     * @param carving the block state of a Tuffie carving
     * @throws IllegalArgumentException if the state lacks the carving stage property
     */
    private static boolean isFinishedFigure(@Nonnull BlockState carving) {
        return carving.getValue(TuffieCarvingBlock.STAGE) == TuffieCarvingStage.FIGURE;
    }

    /**
     * The proposed site and its highest-ranked standable side. Empty if the area is unloaded, the site is unsuitable
     * for an outdoor carving, or there is nowhere to stand.
     */
    private static Optional<CarvingWork> findWorkAtSite(@Nonnull ServerLevel level,
                                                        @Nonnull BlockPos searchCenter,
                                                        @Nonnull TuffieCarvingSiteRanking.Site site) {
        BlockPos carvingPos = searchCenter.offset(site.x(), site.y(), site.z());
        // Clearance and footing checks extend one block past the site and must not load adjacent chunks
        if (!level.isAreaLoaded(carvingPos, 1) || !isOpenOutdoorSite(level, carvingPos)) {
            return Optional.empty();
        }

        return site.workSidesBestFirst().stream()
                .filter(side -> isStandable(level, carvingPos.relative(side)))
                .findFirst()
                .map(side -> new CarvingWork(carvingPos, side));
    }

    /**
     * Whether a new carving may stand at the position: it fits there, the sky is visible from it, and no door, bed, or
     * job site is beside it.
     */
    private static boolean isOpenOutdoorSite(@Nonnull ServerLevel level, @Nonnull BlockPos pos) {
        // The sky check is a light read and rules out indoor spots before the fit check looks up entities
        if (!level.canSeeSky(pos) || !fitsNewCarving(level, pos)) {
            return false;
        }

        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState neighbor = level.getBlockState(pos.relative(side));
            // A carving there would block a door, crowd a bed, or wall off a workstation
            if (neighbor.is(BlockTags.DOORS) || neighbor.is(BlockTags.BEDS) || PoiTypes.forState(neighbor)
                    .filter(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)).isPresent()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a new carving fits at the position: the block is empty or a replaceable plant, with no fluid, the floor
     * under it is sturdy, and no entity is in the way.
     */
    private static boolean fitsNewCarving(@Nonnull ServerLevel level, @Nonnull BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        BlockPos floor = pos.below();
        // A sturdy top face also rules out farmland and dirt paths, which stop short of a full block
        return current.canBeReplaced() && current.getFluidState().isEmpty()
                && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                // A new carving is rough, and the rough shape is the same in every facing
                && level.isUnobstructed(BlockRegistry.TUFFIE_CARVING.get().defaultBlockState(), pos,
                CollisionContext.empty());
    }

    /**
     * Whether a villager can stand at the position: on a sturdy floor, with two blocks of room free of fluid.
     */
    private static boolean isStandable(@Nonnull ServerLevel level, @Nonnull BlockPos pos) {
        BlockPos floor = pos.below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                && isOpenSpace(level, pos)
                && isOpenSpace(level, pos.above());
    }

    private static boolean isOpenSpace(@Nonnull ServerLevel level, @Nonnull BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /**
     * The transition to placement for a new site, to the face cut for a finished figure, or to a regular cut for
     * an earlier stage.
     */
    private StepResult pickWork(@Nonnull BehaviorContext<BaseVillager> context) {
        // Work is picked once, before the run changes anything, so no expected carving means a new one
        if (this.expectedCarvingState == null) {
            return StepResult.transition(CarveStage.PLACE);
        }
        return StepResult.transition(isFinishedFigure(this.expectedCarvingState) ? CarveStage.BIRTH : CarveStage.CARVE);
    }

    /**
     * Builds a sequence that starts with centering the mason on the work spot. Pauses the sequence to walk back
     * whenever the mason moves out of range.
     */
    private BehaviorStep<BaseVillager> atWorkSpot(@Nonnull String name,
                                                  @Nonnull List<BehaviorStep<BaseVillager>> work) {
        List<BehaviorStep<BaseVillager>> steps = new ArrayList<>(work.size() + 1);
        steps.add(this.createStepOntoWorkSpotCenter());
        steps.addAll(work);
        return StayCloseStep.<BaseVillager>builder()
                .name("CarveTuffieBehavior." + name)
                // The walk can end off center, so leave room for the final step toward the center
                .closeEnoughDistance(1.0)
                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 0))
                .actionStep(new SequencedStep<>("CarveTuffieBehavior." + name, steps))
                .build();
    }

    /**
     * Builds a step that moves the mason toward the center of its work spot. After one second the step succeeds
     * even if the mason is still off center.
     */
    private BehaviorStep<BaseVillager> createStepOntoWorkSpotCenter() {
        return TimeBasedStep.<BaseVillager>builder()
                .name("CarveTuffieBehavior.stepOntoWorkSpotCenter")
                .withTickable(ClockTicks.seconds(1).asTickable())
                .onStart(context -> {
                    // A walk still finishing would steer the mason off the center
                    context.getInitiator().getNavigationManager().stop();
                    return StepResult.noOp();
                })
                .everyTick(this::stepTowardWorkSpotCenter)
                .build();
    }

    private StepResult stepTowardWorkSpotCenter(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager mason = context.getInitiator();
        Vec3 center = Vec3.atBottomCenterOf(this.requireWork().workSpot());
        double offsetX = center.x - mason.getX();
        double offsetZ = center.z - mason.getZ();
        if (offsetX * offsetX + offsetZ * offsetZ <= SETTLED_DISTANCE_SQUARED) {
            return StepResult.complete();
        }

        mason.getMoveControl().setWantedPosition(center.x, mason.getY(), center.z,
                mason.getNavigationManager().speedFor(NavigationType.STROLL));
        return StepResult.noOp();
    }

    /**
     * Builds a step that attempts the placement at the peak of the mason's reach and moves on to cutting once the
     * reach ends.
     */
    private BehaviorStep<BaseVillager> createPlaceStep() {
        return TimeBasedStep.<BaseVillager>builder()
                .name("CarveTuffieBehavior.place")
                // Cutting starts another motion, which would cut the reach short right after its peak
                .withTickable(ClockTicks.of(InteractAnimations.INTERACT_DURATION_TICKS).asTickable())
                .onStart(context -> {
                    // Avoid reaching out if the site is already blocked or the mason lacks the required stone
                    String refusal = this.findPlacementRefusal(context);
                    if (refusal != null) {
                        return StepResult.fail(refusal);
                    }

                    context.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    return StepResult.noOp();
                })
                .addKeyFrame(ClockTicks.of(InteractAnimations.INTERACT_PEAK_TICK), this::placeCarving)
                .onEnd(context -> StepResult.transition(CarveStage.CARVE))
                .build();
    }

    /**
     * Places a rough carving facing the work spot and spends up to the stone cost. Leaves the site and inventory
     * unchanged if the site is taken, required stone is missing, or the place event is canceled.
     */
    private StepResult placeCarving(@Nonnull BehaviorContext<BaseVillager> context) {
        String refusal = this.findPlacementRefusal(context);
        if (refusal != null) {
            return StepResult.fail(refusal);
        }

        ServerLevel level = context.getLevel();
        BaseVillager mason = context.getInitiator();
        CarvingWork newCarving = this.requireWork();
        // Ignore mob griefing but let protection mods veto the placement before any stone is spent
        if (EventHooks.onBlockPlace(mason, BlockSnapshot.create(level.dimension(), level, newCarving.carvingPos()),
                Direction.UP)) {
            return StepResult.fail("placement_refused");
        }

        // Held stone is spent even when requirements are bypassed, since the bypass waives only a shortfall
        mason.getSettlementsInventory().consumeMatching(CARVING_STONES, this.config.stoneCost());
        // The figure should face the mason who placed it
        BlockState carving = BlockRegistry.TUFFIE_CARVING.get().defaultBlockState()
                .setValue(TuffieCarvingBlock.FACING, newCarving.workSide())
                .setValue(TuffieCarvingBlock.STAGE, TuffieCarvingStage.ROUGH);
        level.setBlock(newCarving.carvingPos(), carving,
                BlockFlag.of(BlockFlag.SEND_BLOCK_UPDATE, BlockFlag.SEND_CLIENT_UPDATE));
        this.expectedCarvingState = carving;

        Vec3 base = Vec3.atBottomCenterOf(newCarving.carvingPos());
        level.sendParticles(TUFF_PARTICLES, base.x, base.y + 0.1, base.z, 8, 0.3, 0.05, 0.3, 0.05);
        level.playSound(null, newCarving.carvingPos(), SoundEvents.TUFF_PLACE, SoundSource.BLOCKS, 1.0f, 0.8f);
        context.reportEffectCommitted();
        return StepResult.noOp();
    }

    /**
     * The failure code for a blocked site or missing stone, or null if both checks pass.
     */
    @Nullable
    private String findPlacementRefusal(@Nonnull BehaviorContext<BaseVillager> context) {
        if (!fitsNewCarving(context.getLevel(), this.requireWork().carvingPos())) {
            return "site_taken";
        }

        VillagerInventory inventory = context.getInitiator().getSettlementsInventory();
        if (!inventory.requirementsBypassed() && inventory.countMatching(CARVING_STONES) < this.config.stoneCost()) {
            return "stone_missing";
        }
        return null;
    }

    /**
     * Builds a step that schedules strikes at the hammer's impact and runs the finishing step on the last strike.
     */
    private BehaviorStep<BaseVillager> createCutStep(@Nonnull String name,
                                                     @Nonnull BehaviorStep<BaseVillager> finishingStep) {
        // The step ends on the last strike's impact, which finishes the cut instead of chipping
        long lastStrikeImpactTick = (long) (STRIKES_PER_CUT - 1) * CarveAnimations.STRIKE_DURATION_TICKS
                + CarveAnimations.STRIKE_IMPACT_TICK;
        return TimeBasedStep.<BaseVillager>builder()
                .name("CarveTuffieBehavior." + name)
                .withTickable(ClockTicks.of(lastStrikeImpactTick).asTickable())
                .onStart(this::raiseTools)
                .addPeriodicStep(CarveAnimations.STRIKE_DURATION_TICKS, CarveAnimations.STRIKE_IMPACT_TICK,
                        this::strikeChisel)
                .onEnd(finishingStep)
                .build();
    }

    private StepResult raiseTools(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager mason = context.getInitiator();
        mason.setHeldItem(ItemRegistry.HAMMER.get().getDefaultInstance());
        mason.setOffhandItem(ItemRegistry.CHISEL.get().getDefaultInstance());
        mason.setMotion(AnimationArchetype.CARVE);
        return StepResult.noOp();
    }

    /**
     * Chips stone off the strike point toward the mason, with the ring of the chisel.
     */
    private StepResult strikeChisel(@Nonnull BehaviorContext<BaseVillager> context) {
        CarvingWork carving = this.requireWork();
        ServerLevel level = context.getLevel();
        // The face can recede after a cut, so the chips must start on the current outline
        Vec3 strikePoint = carving.strikePoint(level.getBlockState(carving.carvingPos())
                .getShape(level, carving.carvingPos()));
        Direction towardMason = carving.workSide();
        int chips = RandomUtil.RANDOM.nextInt(3, 6);
        for (int chip = 0; chip < chips; chip++) {
            // A count of zero sends one particle whose offsets are its velocity, so each chip flies toward the mason
            level.sendParticles(TUFF_PARTICLES, strikePoint.x, strikePoint.y, strikePoint.z, 0,
                    towardMason.getStepX() + RandomUtil.RANDOM.nextDouble(-0.5, 0.5),
                    RandomUtil.RANDOM.nextDouble(0.2, 0.6),
                    towardMason.getStepZ() + RandomUtil.RANDOM.nextDouble(-0.5, 0.5),
                    1.0);
        }
        level.playSound(null, strikePoint.x, strikePoint.y, strikePoint.z, SoundEvents.TUFF_BRICKS_HIT,
                SoundSource.BLOCKS, 0.8f, RandomUtil.RANDOM.nextFloat(1.3f, 1.6f));
        return StepResult.noOp();
    }

    /**
     * Advances the carving to its next stage under a burst of dust and awards experience if enabled. Fails without
     * changing the carving or rewarding the mason if the block no longer matches the expected state.
     */
    private StepResult finishCut(@Nonnull BehaviorContext<BaseVillager> context) {
        ServerLevel level = context.getLevel();
        BlockPos carvingPos = this.requireWork().carvingPos();
        BlockState carving = level.getBlockState(carvingPos);
        // Two masons can work the same stage, but only the first to finish may advance it
        if (carving != this.expectedCarvingState) {
            return StepResult.fail("carving_changed");
        }

        // Only the finished figure has no next block stage because cutting its face brings it to life
        TuffieCarvingStage nextStage = carving.getValue(TuffieCarvingBlock.STAGE).nextStage().orElseThrow();
        BlockState cut = carving.setValue(TuffieCarvingBlock.STAGE, nextStage);
        level.setBlock(carvingPos, cut, BlockFlag.of(BlockFlag.SEND_BLOCK_UPDATE, BlockFlag.SEND_CLIENT_UPDATE));
        this.expectedCarvingState = cut;

        // The dust covers the block's change of look
        Vec3 middle = Vec3.atCenterOf(carvingPos);
        level.sendParticles(TUFF_PARTICLES, middle.x, middle.y, middle.z, 24, 0.25, 0.25, 0.25, 0.05);
        level.sendParticles(ParticleTypes.POOF, middle.x, middle.y, middle.z, 6, 0.25, 0.2, 0.25, 0.02);
        level.playSound(null, carvingPos, SoundEvents.TUFF_BRICKS_BREAK, SoundSource.BLOCKS, 1.0f, 0.7f);

        BaseVillager mason = context.getInitiator();
        // The tools should be lowered during the pause to inspect the carving
        mason.setMotion(AnimationArchetype.NONE);
        context.reportEffectCommitted();
        this.rewardExperience(mason);
        return StepResult.noOp();
    }

    /**
     * Replaces the figure with a newborn Tuffie bound to the mason, awards experience if enabled, and declares the
     * deed. Fails without changing the world or rewarding the mason if the block no longer matches the expected
     * state, the mason has no room for another Tuffie, or the Tuffie cannot be spawned.
     */
    private StepResult bringFigureToLife(@Nonnull BehaviorContext<BaseVillager> context) {
        ServerLevel level = context.getLevel();
        BaseVillager mason = context.getInitiator();
        BlockPos carvingPos = this.requireWork().carvingPos();
        BlockState figure = level.getBlockState(carvingPos);
        // Two masons can work the same figure, but only the first to finish may wake the Tuffie
        if (figure != this.expectedCarvingState) {
            return StepResult.fail("carving_changed");
        }
        // The limit is checked again because the mason may have gained a Tuffie since the search
        if (!this.hasRoomForAnotherTuffie(level, mason)) {
            return StepResult.fail("tuffie_limit_reached");
        }

        Tuffie tuffie = EntityRegistry.TUFFIE.get().create(level);
        if (tuffie == null) {
            return StepResult.fail("tuffie_not_created");
        }
        Vec3 base = Vec3.atBottomCenterOf(carvingPos);
        // The newborn stands on the plate as the figure did, then drops once the plate crumbles
        tuffie.startAwakeningAt(base.add(0, 2.0 / 16.0, 0), figure.getValue(TuffieCarvingBlock.FACING).toYRot());
        // A collision check would always refuse the spawn, since the figure's own box still fills the spot
        if (!level.addFreshEntity(tuffie)) {
            return StepResult.fail("tuffie_not_spawned");
        }
        // Binding before the spawn succeeds would leave a bond behind if the spawn were refused
        tuffie.bindToVillagerOwner(mason);

        level.setBlock(carvingPos, Blocks.AIR.defaultBlockState(),
                BlockFlag.of(BlockFlag.SEND_BLOCK_UPDATE, BlockFlag.SEND_CLIENT_UPDATE));
        // Still expecting the figure would end the run before the mason could watch the Tuffie wake
        this.expectedCarvingState = null;

        // The block-break level event would spread the plate's particles over a full cube and hide the cracking stone
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.POLISHED_BLACKSTONE.defaultBlockState()),
                base.x, base.y + 1.0 / 16.0, base.z, 20, 0.25, 0.03, 0.25, 0.05);
        level.playSound(null, carvingPos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.0f, 0.8f);

        // The burst hides the swap from the block to the Tuffie
        Vec3 middle = Vec3.atCenterOf(carvingPos);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CHISELED_TUFF_BRICKS.defaultBlockState()),
                middle.x, middle.y, middle.z, 70, 0.3, 0.25, 0.3, 0.05);
        level.sendParticles(ParticleTypes.POOF, middle.x, middle.y, middle.z, 14, 0.3, 0.25, 0.3, 0.04);
        level.playSound(null, carvingPos, SoundEvents.TUFF_BRICKS_BREAK, SoundSource.BLOCKS, 1.0f, 0.9f);

        // The tools should be lowered while the mason watches
        mason.setMotion(AnimationArchetype.NONE);
        context.reportEffectCommitted();
        this.rewardExperience(mason);
        BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.TUFFIE_CARVED, null);
        outcome.recordDeedDetail("a Tuffie");
        context.declarePrimaryDeed(outcome);
        return StepResult.noOp();
    }

    /**
     * The selection required throughout a run.
     *
     * @throws IllegalStateException if no work is selected
     */
    private CarvingWork requireWork() {
        Validate.validState(this.work != null, "No carving work is picked");
        return this.work;
    }

    /**
     * A mason's work assignment beside an existing or proposed carving.
     */
    private record CarvingWork(BlockPos carvingPos, Direction workSide) {

        BlockPos workSpot() {
            return this.carvingPos.relative(this.workSide);
        }

        /**
         * The point on the outline facing the work spot at the chisel's strike height. A miss gives the block's
         * horizontal center at the same height.
         */
        Vec3 strikePoint(@Nonnull VoxelShape carvingShape) {
            Vec3 middleAtStrikeHeight = Vec3.atBottomCenterOf(this.carvingPos).add(0, 0.6, 0);
            BlockHitResult face = carvingShape.clip(middleAtStrikeHeight.relative(this.workSide, 1.0),
                    middleAtStrikeHeight, this.carvingPos);
            // Every carving stage spans the center at this height, so a miss is unexpected
            return face == null ? middleAtStrikeHeight : face.getLocation();
        }

    }

}
