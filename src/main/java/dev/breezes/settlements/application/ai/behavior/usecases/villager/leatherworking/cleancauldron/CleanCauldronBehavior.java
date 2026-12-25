package dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.cleancauldron;

import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.teardown.BlockTeardownObligation;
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
import dev.breezes.settlements.domain.ai.conditions.JobSiteBlockExistsCondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.animation.AnimationArchetype;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.blocks.BlockFlag;
import dev.breezes.settlements.domain.world.blocks.PhysicalBlock;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.CustomLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Scrubs the villager's cauldron and leaves it empty, regardless of what it held before.
 */
@CustomLog(topic = "behavior")
public class CleanCauldronBehavior extends VillagerStateMachineBehavior {

    private static final ClockTicks BUCKET_DURATION = ClockTicks.seconds(1);

    private enum CleanStage implements StageKey {
        CLEAN_CAULDRON,
        END;
    }

    private final JobSiteBlockExistsCondition<BaseVillager> jobSiteBlockExistsCondition;

    @Nullable
    private BlockPos cauldronPos;
    @Nullable
    private Location waterSurface;
    @Nullable
    private TemporaryArtifactHandle drainHandle;

    public CleanCauldronBehavior(CleanCauldronConfig config, BehaviorSupport support) {
        super(log, support, config.experienceReward());

        // Paths lead to the spot above the cauldron, where lava or a low ceiling can leave no room to stand, so a range
        // of 1 would refuse a villager right beside it
        this.jobSiteBlockExistsCondition = new JobSiteBlockExistsCondition<>(CleanCauldronBehavior::isCleanable, 2);
        this.preconditions.add(this.jobSiteBlockExistsCondition);

        this.cauldronPos = null;
        this.waterSurface = null;
        this.drainHandle = null;

        this.initializeStateMachine(this.createControlStep(), CleanStage.END);
    }

    protected StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("CleanCauldronBehavior")
                .initialStage(CleanStage.CLEAN_CAULDRON)
                .stageStepMap(Map.of(
                        CleanStage.CLEAN_CAULDRON, this.createCleanStep()
                ))
                .nextStage(CleanStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager entity,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        if (this.jobSiteBlockExistsCondition.getJobSiteBlock().isEmpty()) {
            this.requestStop("No cauldron block found at job site");
            return;
        }

        PhysicalBlock cauldron = this.jobSiteBlockExistsCondition.getJobSiteBlock().get();
        this.cauldronPos = cauldron.getLocation(false).toBlockPos();
        // Just above a full cauldron's water, which would hide any particles below its surface
        this.waterSurface = cauldron.getLocation(true).add(0, 0.95, 0, false);

        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromBlock(cauldron)));
    }

    @Override
    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull BaseVillager entity,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        return this.cauldronPos != null && world.getBlockState(this.cauldronPos).is(BlockTags.CAULDRONS);
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.getNavigationManager().stop();
        villager.clearHeldItem();
        villager.setMotion(AnimationArchetype.NONE);

        // Clearing the handle leaves any pending drain registered
        this.cauldronPos = null;
        this.waterSurface = null;
        this.drainHandle = null;
    }

    private BehaviorStep<BaseVillager> createCleanStep() {
        TimeBasedStep<BaseVillager> removeOldContents = TimeBasedStep.<BaseVillager>builder()
                .withTickable(BUCKET_DURATION.asTickable())
                .onStart(ctx -> {
                    // Another villager may have borrowed the cauldron during the walk, and this would take its water
                    if (BlockTeardownObligation.hasRecordAt(ctx.getLevel(), this.cauldronPos)) {
                        return StepResult.fail("cauldron_in_use");
                    }

                    BlockState oldContents = ctx.getLevel().getBlockState(this.cauldronPos);
                    if (oldContents.is(Blocks.CAULDRON)) {
                        return StepResult.complete();
                    }

                    ctx.getInitiator().setHeldItem(Items.BUCKET.getDefaultInstance());
                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);

                    // Needs no cleanup because an empty cauldron is how the run should leave it
                    this.setCauldronBlock(ctx.getLevel(), Blocks.CAULDRON.defaultBlockState());

                    if (oldContents.is(Blocks.LAVA_CAULDRON)) {
                        this.waterSurface.displayParticles(ParticleTypes.LAVA, 3, 0.2, 0.1, 0.2, 0.02);
                        this.waterSurface.playSound(SoundEvents.BUCKET_FILL_LAVA, 0.5f, 1.0f, SoundSource.BLOCKS);
                    } else if (oldContents.is(Blocks.POWDER_SNOW_CAULDRON)) {
                        this.waterSurface.displayParticles(ParticleTypes.SNOWFLAKE, 6, 0.2, 0.1, 0.2, 0.02);
                        this.waterSurface.playSound(SoundEvents.BUCKET_FILL_POWDER_SNOW, 0.5f, 1.0f, SoundSource.BLOCKS);
                    } else {
                        this.waterSurface.displayParticles(ParticleTypes.SPLASH, 6, 0.2, 0.1, 0.2, 0.02);
                        this.waterSurface.playSound(SoundEvents.BUCKET_FILL, 0.5f, 1.0f, SoundSource.BLOCKS);
                    }
                    return StepResult.noOp();
                })
                .onEnd(ctx -> {
                    ctx.getInitiator().clearHeldItem();
                    return StepResult.noOp();
                })
                .build();

        TimeBasedStep<BaseVillager> addCleanWater = TimeBasedStep.<BaseVillager>builder()
                .withTickable(BUCKET_DURATION.asTickable())
                .onStart(ctx -> {
                    // An empty cauldron can be borrowed, so check again now that the old contents are gone
                    if (BlockTeardownObligation.hasRecordAt(ctx.getLevel(), this.cauldronPos)) {
                        return StepResult.fail("cauldron_in_use");
                    }

                    ctx.getInitiator().setHeldItem(Items.WATER_BUCKET.getDefaultInstance());
                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);

                    this.setCauldronBlock(ctx.getLevel(), Blocks.WATER_CAULDRON.defaultBlockState()
                            .setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL));
                    this.drainHandle = ctx.getTeardownScope().track(ctx.getLevel(), new RestoreBlockObligation(this.cauldronPos,
                            BuiltInRegistries.BLOCK.getKey(Blocks.CAULDRON),
                            BuiltInRegistries.BLOCK.getKey(Blocks.WATER_CAULDRON)));

                    this.waterSurface.displayParticles(ParticleTypes.SPLASH, 6, 0.2, 0.1, 0.2, 0.02);
                    this.waterSurface.playSound(SoundEvents.BUCKET_EMPTY, 0.5f, 1.0f, SoundSource.BLOCKS);
                    return StepResult.noOp();
                })
                .onEnd(ctx -> {
                    ctx.getInitiator().clearHeldItem();
                    return StepResult.noOp();
                })
                .build();

        TimeBasedStep<BaseVillager> scrub = TimeBasedStep.<BaseVillager>builder()
                .withTickable(ClockTicks.seconds(5).asTickable())
                .onStart(ctx -> {
                    ctx.getInitiator().setHeldItem(Items.BRUSH.getDefaultInstance());
                    return StepResult.noOp();
                })
                .addPeriodicStep(20, ctx -> {
                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    this.waterSurface.playSound(SoundEvents.BRUSH_GENERIC, 0.5f, 1.0f, SoundSource.BLOCKS);
                    return StepResult.noOp();
                })
                .addPeriodicStep(5, ctx -> {
                    this.waterSurface.displayParticles(ParticleTypes.BUBBLE_POP, 4, 0.2, 0.05, 0.2, 0.01);
                    this.waterSurface.displayParticles(ParticleTypes.SPLASH, 4, 0.25, 0.1, 0.25, 0.02);
                    return StepResult.noOp();
                })
                .onEnd(ctx -> {
                    ctx.getInitiator().clearHeldItem();
                    return StepResult.noOp();
                })
                .build();

        TimeBasedStep<BaseVillager> drain = TimeBasedStep.<BaseVillager>builder()
                .withTickable(BUCKET_DURATION.asTickable())
                .onStart(ctx -> {
                    ctx.getInitiator().setHeldItem(Items.BUCKET.getDefaultInstance());
                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);

                    this.drainHandle.dispose(ctx.getLevel());
                    this.drainHandle = null;

                    this.waterSurface.displayParticles(ParticleTypes.SPLASH, 5, 0.2, 0.1, 0.2, 0.02);
                    this.waterSurface.playSound(SoundEvents.BUCKET_FILL, 0.5f, 1.0f, SoundSource.BLOCKS);
                    return StepResult.noOp();
                })
                .onEnd(ctx -> {
                    ctx.getInitiator().clearHeldItem();
                    this.rewardExperience(ctx.getInitiator());

                    BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.CAULDRON_CLEANED, null);
                    outcome.markSucceeded();
                    ctx.declarePrimaryDeed(outcome);
                    return StepResult.complete();
                })
                .build();

        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(2.0)
                .navigateStep(NavigateToTargetStep.<BaseVillager>builder()
                        .navigationType(NavigationType.WALK)
                        .completionDistance(1)
                        // Its reach check would refuse the same cauldrons, and the precondition has already checked the way
                        .reachabilityGated(false)
                        .build())
                .actionStep(new SequencedStep<>("CleanCauldronBehavior.sequence",
                        List.of(removeOldContents, addCleanWater, scrub, drain)))
                .build();
    }

    private void setCauldronBlock(@Nonnull ServerLevel level, @Nonnull BlockState state) {
        level.setBlock(this.cauldronPos, state,
                BlockFlag.of(BlockFlag.SEND_BLOCK_UPDATE, BlockFlag.SEND_CLIENT_UPDATE));
    }

    /**
     * Returns whether the block is a cauldron that no villager is using.
     */
    private static boolean isCleanable(@Nullable PhysicalBlock block) {
        return block != null
                && block.getBlockState().is(BlockTags.CAULDRONS)
                && block.getLevel() instanceof ServerLevel level
                && !BlockTeardownObligation.hasRecordAt(level, block.getLocation(false).toBlockPos());
    }

}
