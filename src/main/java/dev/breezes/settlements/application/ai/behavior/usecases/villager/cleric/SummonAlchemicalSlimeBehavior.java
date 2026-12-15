package dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric;

import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.teardown.RestoreBlockObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.TemporaryArtifactHandle;
import dev.breezes.settlements.application.ai.behavior.workflow.staged.StagedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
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
import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.animation.AnimationArchetype;
import dev.breezes.settlements.domain.animation.InteractAnimations;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.blocks.BlockFlag;
import dev.breezes.settlements.domain.world.blocks.PhysicalBlock;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import dev.breezes.settlements.infrastructure.network.features.ui.toss.packet.ClientBoundItemTossPacket;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.CustomLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * A cleric work behavior that summons an alchemical slime bound to the cleric without equipping any items.
 * The ritual borrows an empty cauldron, changes it only while it is in the state the ritual left it in, and leaves it
 * empty: the water becomes the slime.
 */
@CustomLog(topic = "behavior")
public class SummonAlchemicalSlimeBehavior extends VillagerStateMachineBehavior {

    private static final int CAULDRON_SEARCH_RADIUS = 32;
    // Each check is a path search on the server thread, so only the nearest few empty cauldrons are tried
    private static final int MAX_CAULDRON_REACHABILITY_CHECKS = 3;
    private static final double CLOSE_ENOUGH_DISTANCE = 2.0;

    private static final ClockTicks FILL_DURATION = ClockTicks.seconds(0.5);
    private static final ClockTicks TOSS_FLIGHT = ClockTicks.of(10);
    // Leave the splash one tick before completion so its keyframe can fire
    private static final ClockTicks TOSS_DURATION = ClockTicks.of(InteractAnimations.INTERACT_PEAK_TICK
            + TOSS_FLIGHT.getTicks() + 1);
    private static final ClockTicks BREW_DURATION = ClockTicks.seconds(2);
    private static final ClockTicks SLIME_EMERGE_DURATION = ClockTicks.seconds(1);

    // Height of a full water cauldron's surface above the cauldron's base
    private static final double WATER_SURFACE_HEIGHT = 15.0 / 16.0;
    private static final double BREW_PARTICLE_SPREAD = 0.25;
    private static final int BREW_PARTICLE_INTERVAL_TICKS = 2;
    private static final double BREW_PARTICLE_RISE_SPEED = 0.08;

    // The first tick of the hop lifts the slime above the rim before it moves sideways
    private static final double SLIME_HOP_VERTICAL_SPEED = 0.42;
    private static final double SLIME_HOP_HORIZONTAL_SPEED = 0.2;

    private enum SummonStage implements StageKey {
        SUMMON,
        END;
    }

    private final SummonAlchemicalSlimeConfig config;

    /**
     * The selected empty cauldron, or null before selection, after a failed search, or after the ritual stops.
     */
    @Nullable
    private BlockPos candidateCauldronPos;
    @Nullable
    private BlockPos cauldronPos;
    @Nullable
    private Location waterSurface;
    /**
     * Tracks the cauldron's restoration while the ritual holds it filled, and is null otherwise.
     */
    @Nullable
    private TemporaryArtifactHandle restoreHandle;

    public SummonAlchemicalSlimeBehavior(SummonAlchemicalSlimeConfig config, BehaviorSupport support) {
        super(log, support, config.experienceReward());

        this.config = config;
        this.candidateCauldronPos = null;
        this.cauldronPos = null;
        this.waterSurface = null;
        this.restoreHandle = null;

        this.preconditions.add(ICondition.named("OwnedSlimesBelowLimit", this::hasRoomForAnotherSlime));
        this.preconditions.add(ICondition.named("EmptyCauldronAvailable", this::selectReachableEmptyCauldron));

        this.initializeStateMachine(this.createControlStep(), SummonStage.END);
    }

    protected StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("SummonAlchemicalSlimeBehavior")
                .initialStage(SummonStage.SUMMON)
                .stageStepMap(Map.of(SummonStage.SUMMON, this.createSummonStep()))
                .nextStage(SummonStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager entity,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        if (this.candidateCauldronPos == null) {
            this.requestStop("No empty cauldron picked");
            return;
        }

        this.cauldronPos = this.candidateCauldronPos;
        Location cauldronLocation = Location.of(this.cauldronPos, world);
        this.waterSurface = cauldronLocation.center(true).add(0, WATER_SURFACE_HEIGHT, 0, false);

        PhysicalBlock cauldron = cauldronLocation.getBlock().orElseThrow();
        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromBlock(cauldron)));
    }

    @Override
    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull BaseVillager entity,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        // A block read in an unloaded chunk would load it
        if (this.cauldronPos == null || !world.isLoaded(this.cauldronPos)) {
            return false;
        }

        BlockState current = world.getBlockState(this.cauldronPos);
        if (this.restoreHandle != null && !isFullWaterCauldron(current)) {
            // Restoring a changed cauldron could discard water the ritual no longer controls
            this.cancelRestoration();
            return false;
        }
        return current.is(Blocks.CAULDRON) || current.is(Blocks.WATER_CAULDRON);
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.getNavigationManager().stop();
        villager.setMotion(AnimationArchetype.NONE);

        // Keep any pending restoration registered so an interrupted ritual can still drain its fill
        this.candidateCauldronPos = null;
        this.cauldronPos = null;
        this.waterSurface = null;
        this.restoreHandle = null;
    }

    private boolean hasRoomForAnotherSlime(@Nullable BaseVillager villager) {
        if (villager == null) {
            return false;
        }

        int limit = this.config.expertiseSlimeLimit().getOrDefault(villager.getExpertise().getConfigName(), 0);
        if (!(villager.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        // The record counts unloaded slimes too, so unloading a slime never frees space under the cap
        int owned = PetOwnershipSavedData.get(serverLevel)
                .countOf(villager.getUUID(), EntityRegistry.ALCHEMICAL_SLIME.get());
        return owned < limit;
    }

    /**
     * Returns whether the search selected a cauldron and saved its position. Selects the nearest loaded, empty,
     * reachable leatherworker point of interest with room above it, within the search radius, trying at most a few
     * empty candidates for reachability. Centers the search on the cleric's job site in this dimension, or on the
     * cleric if there is no such job site.
     * Returns false for a null villager, a villager outside a server level, or a villager at or above the slime limit.
     */
    private boolean selectReachableEmptyCauldron(@Nullable BaseVillager villager) {
        this.candidateCauldronPos = null;
        // A cleric at the cap can skip scanning point-of-interest data in every nearby chunk section
        if (villager == null || !(villager.level() instanceof ServerLevel level)
                || !this.hasRoomForAnotherSlime(villager)) {
            return false;
        }

        BlockPos searchCenter = villager.getBrain()
                .getMemory(MemoryModuleType.JOB_SITE)
                .filter(jobSite -> jobSite.dimension() == level.dimension())
                .map(GlobalPos::pos)
                .orElse(villager.blockPosition());
        // A borrowed cauldron requires no point-of-interest ticket
        this.candidateCauldronPos = level.getPoiManager()
                .getInRange(poiType -> poiType.is(PoiTypes.LEATHERWORKER), searchCenter, CAULDRON_SEARCH_RADIUS,
                        PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .sorted(Comparator.comparingDouble(pos -> pos.distSqr(searchCenter)))
                // A block read in an unloaded chunk would load it
                .filter(pos -> level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.CAULDRON)
                        && hasRoomAboveCauldron(level, pos))
                .limit(MAX_CAULDRON_REACHABILITY_CHECKS)
                .filter(pos -> villager.getNavigationManager().canReach(Location.of(pos, level), 1))
                .findFirst()
                .orElse(null);
        return this.candidateCauldronPos != null;
    }

    private BehaviorStep<BaseVillager> createSummonStep() {
        TimeBasedStep<BaseVillager> fill = TimeBasedStep.<BaseVillager>builder()
                .withTickable(FILL_DURATION.asTickable())
                .onStart(ctx -> {
                    if (this.cauldronPos == null || this.waterSurface == null) {
                        return StepResult.fail("cauldron_missing");
                    }
                    if (!ctx.getLevel().getBlockState(this.cauldronPos).is(Blocks.CAULDRON)) {
                        return StepResult.fail("cauldron_not_empty");
                    }

                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    this.setCauldronBlock(ctx.getLevel(), Blocks.WATER_CAULDRON.defaultBlockState()
                            .setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL));
                    this.restoreHandle = ctx.getTeardownScope().track(new RestoreBlockObligation(this.cauldronPos,
                            BuiltInRegistries.BLOCK.getKey(Blocks.CAULDRON),
                            BuiltInRegistries.BLOCK.getKey(Blocks.WATER_CAULDRON)));

                    this.waterSurface.displayParticles(ParticleTypes.SPLASH, 6, 0.2, 0.1, 0.2, 0.02);
                    this.waterSurface.playSound(SoundEvents.BUCKET_EMPTY, 0.5f, 1.0f, SoundSource.BLOCKS);
                    return StepResult.noOp();
                })
                .build();

        TimeBasedStep<BaseVillager> brew = TimeBasedStep.<BaseVillager>builder()
                .withTickable(BREW_DURATION.asTickable())
                .onStart(ctx -> {
                    if (!this.isTrackedCauldronStillFull(ctx)) {
                        return this.abandonRitual("cauldron_changed");
                    }

                    this.waterSurface.playSound(SoundEvents.BREWING_STAND_BREW, 0.6f, 1.0f, SoundSource.BLOCKS);
                    return StepResult.noOp();
                })
                .addPeriodicStep(BREW_PARTICLE_INTERVAL_TICKS, ctx -> {
                    if (this.waterSurface == null) {
                        return StepResult.noOp();
                    }

                    Location rising = this.waterSurface.add(
                            RandomUtil.RANDOM.nextDouble(-BREW_PARTICLE_SPREAD, BREW_PARTICLE_SPREAD), 0,
                            RandomUtil.RANDOM.nextDouble(-BREW_PARTICLE_SPREAD, BREW_PARTICLE_SPREAD), true);
                    // A count of zero sends one particle whose offsets are its velocity
                    rising.displayParticles(ParticleTypes.WITCH, 0, 0, 1, 0, BREW_PARTICLE_RISE_SPEED);
                    return StepResult.noOp();
                })
                .build();

        TimeBasedStep<BaseVillager> turnWaterIntoSlime = TimeBasedStep.<BaseVillager>builder()
                .withTickable(SLIME_EMERGE_DURATION.asTickable())
                .onStart(ctx -> {
                    if (!this.isTrackedCauldronStillFull(ctx)) {
                        return this.abandonRitual("cauldron_changed");
                    }
                    // The cap is checked again because another slime may have been bonded since the start
                    if (!this.hasRoomForAnotherSlime(ctx.getInitiator())) {
                        return StepResult.fail("slime_limit_reached");
                    }

                    AlchemicalSlime slime = EntityRegistry.ALCHEMICAL_SLIME.get().create(ctx.getLevel());
                    if (slime == null) {
                        return StepResult.fail("slime_not_created");
                    }
                    slime.moveTo(this.waterSurface.getX(), this.waterSurface.getY(), this.waterSurface.getZ(),
                            RandomUtil.RANDOM.nextFloat() * 360.0f, 0.0f);
                    // A block placed on the cauldron since the search would trap the slime inside it
                    if (!ctx.getLevel().noCollision(slime)) {
                        return StepResult.fail("slime_blocked");
                    }
                    slime.setDeltaMovement(this.calculateSlimeLaunchVelocity(ctx.getInitiator()));
                    if (!ctx.getLevel().addFreshEntity(slime)) {
                        return StepResult.fail("slime_not_spawned");
                    }
                    // Bound once the slime is in the world, so a refused spawn never leaves a bond behind
                    slime.bindToVillagerOwner(ctx.getInitiator());

                    // The water becomes the slime, so the cauldron empties as it emerges
                    this.setCauldronBlock(ctx.getLevel(), Blocks.CAULDRON.defaultBlockState());
                    this.restoreHandle.dispose(ctx.getLevel());
                    this.restoreHandle = null;

                    this.waterSurface.displayParticles(ParticleTypes.SPLASH, 12, 0.2, 0.1, 0.2, 0.05);
                    this.waterSurface.displayParticles(ParticleTypes.WITCH, 12, 0.2, 0.2, 0.2, 0.1);
                    this.waterSurface.playSound(SoundEvents.SLIME_SQUISH, 0.8f, 1.2f, SoundSource.BLOCKS);

                    ctx.reportEffectCommitted();
                    this.rewardExperience(ctx.getInitiator());
                    BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.ALCHEMICAL_SLIME_SUMMONED, null);
                    outcome.recordDeedDetail("an alchemical slime");
                    ctx.declarePrimaryDeed(outcome);
                    return StepResult.noOp();
                })
                .build();

        List<BehaviorStep<BaseVillager>> ritual = List.of(
                fill,
                this.createTossStep(Items.SLIME_BALL),
                this.createTossStep(Items.ENDER_PEARL),
                this.createTossStep(Items.NETHER_WART),
                brew,
                turnWaterIntoSlime);
        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(CLOSE_ENOUGH_DISTANCE)
                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 1))
                .actionStep(new SequencedStep<>("SummonAlchemicalSlimeBehavior.sequence", ritual))
                .build();
    }

    /**
     * Creates a toss into the cauldron that launches at the peak of the cleric's reach and splashes on arrival.
     */
    private BehaviorStep<BaseVillager> createTossStep(@Nonnull Item item) {
        return TimeBasedStep.<BaseVillager>builder()
                .withTickable(TOSS_DURATION.asTickable())
                .onStart(ctx -> {
                    if (!this.isTrackedCauldronStillFull(ctx)) {
                        return this.abandonRitual("cauldron_changed");
                    }

                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    return StepResult.noOp();
                })
                .addKeyFrame(ClockTicks.of(InteractAnimations.INTERACT_PEAK_TICK), ctx -> {
                    if (this.waterSurface != null) {
                        // A visual toss avoids equipping a stack that could drop when the cleric dies
                        PacketDistributor.sendToPlayersTrackingEntity(ctx.getInitiator(),
                                ClientBoundItemTossPacket.villagerToWorldPoint(ctx.getInitiator(),
                                        this.waterSurface.toVec3(), item.getDefaultInstance(),
                                        TOSS_FLIGHT.getTicksAsInt()));
                    }
                    return StepResult.noOp();
                })
                .addKeyFrame(ClockTicks.of(InteractAnimations.INTERACT_PEAK_TICK + TOSS_FLIGHT.getTicks()), ctx -> {
                    if (this.waterSurface != null) {
                        this.waterSurface.displayParticles(ParticleTypes.SPLASH, 6, 0.15, 0.05, 0.15, 0.02);
                        this.waterSurface.playSound(SoundEvents.GENERIC_SPLASH, 0.25f, 1.2f, SoundSource.BLOCKS);
                    }
                    return StepResult.noOp();
                })
                .build();
    }

    /**
     * Whether the ritual is tracking the cauldron as filled and the cauldron is still full of water.
     */
    private boolean isTrackedCauldronStillFull(@Nonnull BehaviorContext<BaseVillager> context) {
        return this.cauldronPos != null
                && this.waterSurface != null
                && this.restoreHandle != null
                && isFullWaterCauldron(context.getLevel().getBlockState(this.cauldronPos));
    }

    /**
     * Cancels restoration of a changed cauldron and returns the specified failure. Leaves the cauldron as it is.
     */
    private StepResult abandonRitual(@Nonnull String failureCode) {
        this.cancelRestoration();
        return StepResult.fail(failureCode);
    }

    private void cancelRestoration() {
        if (this.restoreHandle != null) {
            this.restoreHandle.cancel();
            this.restoreHandle = null;
        }
    }

    private void setCauldronBlock(@Nonnull ServerLevel level, @Nonnull BlockState state) {
        if (this.cauldronPos == null) {
            return;
        }
        level.setBlock(this.cauldronPos, state,
                BlockFlag.of(BlockFlag.SEND_BLOCK_UPDATE, BlockFlag.SEND_CLIENT_UPDATE));
    }

    /**
     * The upward launch velocity toward the cleric, or east if the cleric is nearly centered over the cauldron.
     * Requires a known water surface.
     */
    private Vec3 calculateSlimeLaunchVelocity(@Nonnull BaseVillager cleric) {
        Vec3 towardCleric = new Vec3(cleric.getX() - this.waterSurface.getX(), 0,
                cleric.getZ() - this.waterSurface.getZ());
        if (towardCleric.lengthSqr() < 1.0E-4) {
            towardCleric = new Vec3(1, 0, 0);
        }
        Vec3 horizontal = towardCleric.normalize().scale(SLIME_HOP_HORIZONTAL_SPEED);
        return new Vec3(horizontal.x, SLIME_HOP_VERTICAL_SPEED, horizontal.z);
    }

    private static boolean isFullWaterCauldron(@Nonnull BlockState state) {
        return state.is(Blocks.WATER_CAULDRON)
                && state.getValue(LayeredCauldronBlock.LEVEL) == LayeredCauldronBlock.MAX_FILL_LEVEL;
    }

    /**
     * Whether the block on top of the cauldron has no collision, so a slime can emerge over the rim.
     */
    private static boolean hasRoomAboveCauldron(@Nonnull ServerLevel level, @Nonnull BlockPos cauldronPos) {
        BlockPos abovePos = cauldronPos.above();
        return level.getBlockState(abovePos).getCollisionShape(level, abovePos).isEmpty();
    }

}
