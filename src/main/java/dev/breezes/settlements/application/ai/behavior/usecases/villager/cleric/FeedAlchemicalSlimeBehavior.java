package dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric;

import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.workflow.staged.StagedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorOutcome;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.TargetState;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.Targetable;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.BehaviorStep;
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
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import dev.breezes.settlements.infrastructure.network.features.ui.toss.packet.ClientBoundItemTossPacket;
import lombok.CustomLog;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A cleric leisure behavior that tosses a slime ball to the nearest owned alchemical slime that can still grow, and
 * the slime eats it on arrival. Slime balls are unlimited, so nothing is equipped on the cleric or taken from its
 * inventory.
 */
@CustomLog(topic = "behavior")
public class FeedAlchemicalSlimeBehavior extends VillagerStateMachineBehavior {

    private static final double SLIME_SEARCH_RANGE = 24.0;
    private static final double CLOSE_ENOUGH_DISTANCE = 2.5;
    private static final int NAVIGATION_COMPLETION_DISTANCE = 2;

    private static final ClockTicks TOSS_FLIGHT = ClockTicks.of(10);
    // Leave the arrival one tick before completion so its keyframe can fire
    private static final ClockTicks TOSS_DURATION = ClockTicks.of(InteractAnimations.INTERACT_PEAK_TICK
            + TOSS_FLIGHT.getTicks() + 1);

    private enum FeedStage implements StageKey {
        FEED_SLIME,
        END;
    }

    /**
     * The selected slime, or null before selection, after a failed search, or after the run stops.
     */
    @Nullable
    private AlchemicalSlime targetSlime;

    public FeedAlchemicalSlimeBehavior(@Nonnull BehaviorSupport support) {
        super(log, support);
        this.targetSlime = null;

        this.preconditions.add(ICondition.named("OwnedSlimeCanGrowNearby", this::selectNearestGrowableSlime));
        // TODO: do we need a step that requires a slime ball?

        this.initializeStateMachine(this.createControlStep(), FeedStage.END);
    }

    private StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("FeedAlchemicalSlimeBehavior")
                .initialStage(FeedStage.FEED_SLIME)
                .stageStepMap(Map.of(FeedStage.FEED_SLIME, this.createFeedSlimeStep()))
                .nextStage(FeedStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    private BehaviorStep<BaseVillager> createFeedSlimeStep() {
        TimeBasedStep<BaseVillager> tossStep = TimeBasedStep.<BaseVillager>builder()
                .withTickable(TOSS_DURATION.asTickable())
                .onStart(ctx -> {
                    if (!this.isTargetSlimeStillFeedable(ctx.getLevel())) {
                        return StepResult.complete();
                    }

                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    return StepResult.noOp();
                })
                .addKeyFrame(ClockTicks.of(InteractAnimations.INTERACT_PEAK_TICK), ctx -> {
                    if (!this.isTargetSlimeStillFeedable(ctx.getLevel())) {
                        return StepResult.complete();
                    }

                    // A visual toss avoids equipping a stack that could drop when the cleric dies
                    PacketDistributor.sendToPlayersTrackingEntity(ctx.getInitiator(),
                            ClientBoundItemTossPacket.villagerToEntityCenter(ctx.getInitiator(), this.targetSlime,
                                    Items.SLIME_BALL.getDefaultInstance(), TOSS_FLIGHT.getTicksAsInt()));
                    return StepResult.noOp();
                })
                .addKeyFrame(ClockTicks.of(InteractAnimations.INTERACT_PEAK_TICK + TOSS_FLIGHT.getTicks()),
                        this::eatArrivedSlimeBall)
                .build();

        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(CLOSE_ENOUGH_DISTANCE)
                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, NAVIGATION_COMPLETION_DISTANCE))
                .actionStep(tossStep)
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        // Re-validate: the slime may have grown, died, or unloaded since the precondition check
        if (!this.selectNearestGrowableSlime(villager) || this.targetSlime == null) {
            this.requestStop("No owned slime that can grow within range");
            return;
        }

        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromEntity(this.targetSlime)));
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.setMotion(AnimationArchetype.NONE);
        villager.getNavigationManager().stop();

        this.targetSlime = null;
    }

    /**
     * Returns whether a slime was selected and saved as the target: the nearest slime this cleric owns that is loaded,
     * alive, in the cleric's level, within the search range, and able to grow. Returns false for a null villager or
     * one outside a server level.
     */
    private boolean selectNearestGrowableSlime(@Nullable BaseVillager villager) {
        this.targetSlime = null;
        if (villager == null || !(villager.level() instanceof ServerLevel level)) {
            return false;
        }

        List<UUID> ownedSlimeIds = PetOwnershipSavedData.get(level)
                .petIdsOf(villager.getUUID(), EntityRegistry.ALCHEMICAL_SLIME.get());
        double nearestDistanceSquared = SLIME_SEARCH_RANGE * SLIME_SEARCH_RANGE;
        for (UUID slimeId : ownedSlimeIds) {
            if (!(level.getEntity(slimeId) instanceof AlchemicalSlime slime) || !slime.isAlive()
                    || !villager.getUUID().equals(slime.getOwnerUUID()) || !slime.canGrowMaxHealth()) {
                continue;
            }

            double distanceSquared = villager.distanceToSqr(slime);
            if (distanceSquared <= nearestDistanceSquared) {
                nearestDistanceSquared = distanceSquared;
                this.targetSlime = slime;
            }
        }
        return this.targetSlime != null;
    }

    private boolean isTargetSlimeStillFeedable(@Nonnull Level level) {
        return this.targetSlime != null
                && this.targetSlime.isAlive()
                && this.targetSlime.level() == level
                && this.targetSlime.canGrowMaxHealth();
    }

    /**
     * Has the slime eat the ball that just arrived, and declares the deed only when it did. A slime that is gone or
     * filled up during the flight ends the run with nothing declared.
     */
    private StepResult eatArrivedSlimeBall(@Nonnull BehaviorContext<BaseVillager> context) {
        if (this.targetSlime == null || !this.targetSlime.isAlive() || this.targetSlime.level() != context.getLevel()
                || !this.targetSlime.tryEatSlimeBall()) {
            return StepResult.complete();
        }

        context.reportEffectCommitted();
        BehaviorOutcome feedOutcome = BehaviorOutcome.forDeed(WorldEventType.ALCHEMICAL_SLIME_FED, null);
        feedOutcome.markSucceeded();
        context.declarePrimaryDeed(feedOutcome);
        return StepResult.noOp();
    }

}
