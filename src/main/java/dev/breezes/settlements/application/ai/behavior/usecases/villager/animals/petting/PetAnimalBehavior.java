package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.petting;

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
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StageKey;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StepResult;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.TimeBasedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.NavigateToTargetStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.StayCloseStep;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.animation.AnimationArchetype;
import dev.breezes.settlements.domain.tags.SettlementsEntityTypeTags;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetReaction;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.Pettable;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.CustomLog;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;

@CustomLog(topic = "behavior")
public class PetAnimalBehavior extends VillagerStateMachineBehavior {

    private static final double CLOSE_ENOUGH_DISTANCE = 2.0D;
    private static final int NAVIGATION_COMPLETION_DISTANCE = 1;
    private static final ClockTicks APPROACH_TIMEOUT = ClockTicks.seconds(30);
    // Covers the pets themselves plus the walks back to an animal that moves away between them
    private static final ClockTicks PET_TIMEOUT = ClockTicks.seconds(20);
    public static final ClockTicks MAX_RUN_DURATION = ClockTicks.of(APPROACH_TIMEOUT.getTicks() * 2);

    private static final int PET_INTERVAL_TICKS = ClockTicks.seconds(1).getTicksAsInt();

    private enum PetStage implements StageKey {
        APPROACH,
        PET,
        PET_TIMED_OUT,
        END;
    }

    private final PetAnimalConfig config;

    @Nullable
    private final LivingEntity targetAnimal;
    private boolean petLanded;

    /**
     * @param targetAnimal the animal the rule selected; the behavior never searches for another
     */
    public PetAnimalBehavior(@Nonnull PetAnimalConfig config,
                             @Nonnull BehaviorSupport support,
                             @Nullable LivingEntity targetAnimal) {
        super(log, support);
        this.config = config;
        this.targetAnimal = targetAnimal;

        this.preconditions.add(ICondition.named("Selected animal is pettable",
                villager -> villager != null && this.targetAnimal != null && isPettable(this.targetAnimal, villager.level())));

        this.initializeStateMachine(this.createControlStep(), PetStage.END);
    }

    private StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("PetAnimalBehavior")
                .initialStage(PetStage.APPROACH)
                .stageStepMap(Map.of(
                        PetStage.APPROACH, this.createApproachStep(),
                        PetStage.PET, this.createPetWithinReachStep(),
                        PetStage.PET_TIMED_OUT, ctx -> this.endVisitAsSuccessIfPetLanded()))
                .nextStage(PetStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    private BehaviorStep<BaseVillager> createApproachStep() {
        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(CLOSE_ENOUGH_DISTANCE)
                .navigateStep(this.createNavigateStep())
                .actionStep(ctx -> StepResult.transition(PetStage.PET))
                .timeoutTicks(APPROACH_TIMEOUT.getTicksAsInt())
                .build();
    }

    private NavigateToTargetStep<BaseVillager> createNavigateStep() {
        return NavigateToTargetStep.<BaseVillager>builder()
                .navigationType(NavigationType.WALK)
                .completionDistance(NAVIGATION_COMPLETION_DISTANCE)
                .build();
    }

    /**
     * Pets only while the animal is within reach and walks back to it otherwise, so the pet timer pauses while the
     * villager follows an animal that moved away.
     */
    private BehaviorStep<BaseVillager> createPetWithinReachStep() {
        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(CLOSE_ENOUGH_DISTANCE)
                .navigateStep(this.createNavigateStep())
                .actionStep(this.createPetStep())
                .timeoutTicks(PET_TIMEOUT.getTicksAsInt())
                .timeoutTransition(PetStage.PET_TIMED_OUT)
                .build();
    }

    private BehaviorStep<BaseVillager> createPetStep() {
        return TimeBasedStep.<BaseVillager>builder()
                .withTickable(ClockTicks.seconds(this.config.petCount()).asTickable())
                .onStart(ctx -> {
                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    return StepResult.noOp();
                })
                .addPeriodicStep(PET_INTERVAL_TICKS, ctx -> {
                    this.performPet(ctx);
                    return StepResult.noOp();
                })
                .onEnd(ctx -> this.endVisitAsSuccessIfPetLanded())
                .build();
    }

    private StepResult endVisitAsSuccessIfPetLanded() {
        return this.petLanded ? StepResult.transition(PetStage.END) : StepResult.fail("no_pet_landed");
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        this.petLanded = false;

        LivingEntity animal = this.targetAnimal;
        if (animal == null) {
            context.reportAttemptFailed();
            this.requestStop("No animal was selected");
            return;
        }

        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromEntity(animal)));
        context.setState(BehaviorStateType.LOOK_TARGET, LookState.ofEntity(animal));
    }

    @Override
    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        if (this.targetAnimal != null && isPettable(this.targetAnimal, world)) {
            return true;
        }

        if (!this.petLanded) {
            context.reportAttemptFailed();
        }
        return false;
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.setMotion(AnimationArchetype.NONE);
        villager.getNavigationManager().stop();

        this.petLanded = false;
    }

    /**
     * Returns whether the animal is alive, in the level, a member of the pettable tag, and not annoyed by petting.
     */
    public static boolean isPettable(@Nonnull LivingEntity animal, @Nonnull Level level) {
        return animal.isAlive()
                && animal.level() == level
                && animal.getType().is(SettlementsEntityTypeTags.PETTABLE)
                && !(animal instanceof Pettable pettable && pettable.isAnnoyedByPetting());
    }

    private void performPet(@Nonnull BehaviorContext<BaseVillager> context) {
        LivingEntity animal = this.targetAnimal;
        if (animal == null || !isPettable(animal, context.getLevel())) {
            return;
        }

        boolean landed = animal instanceof Pettable pettable
                ? pettable.pet(context.getInitiator())
                : PetReaction.triggerGeneric(animal);
        if (!landed || this.petLanded) {
            return;
        }

        this.petLanded = true;
        context.reportEffectCommitted();
        BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.ANIMAL_PETTED, null);
        outcome.markSucceeded();
        context.declarePrimaryDeed(outcome);
    }

}
