package dev.breezes.settlements.application.ai.behavior.usecases.villager.support;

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
import dev.breezes.settlements.bootstrap.registry.items.ItemRegistry;
import dev.breezes.settlements.bootstrap.registry.particles.ParticleRegistry;
import dev.breezes.settlements.bootstrap.registry.sounds.SoundRegistry;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.animation.AnimationArchetype;
import dev.breezes.settlements.domain.animation.RepairIronGolemAnimations;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.inventory.VillagerInventory;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.CustomLog;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;

@CustomLog(topic = "behavior")
public class RepairIronGolemBehavior extends VillagerStateMachineBehavior {

    private static final double CLOSE_ENOUGH_DISTANCE = 2.0;
    private static final float HEAL_AMOUNT = 25.0f;
    private static final int DEFAULT_REPAIR_ATTEMPTS = 1;
    private static final int BUFF_DURATION_TICKS = ClockTicks.minutes(20).getTicksAsInt();

    private enum RepairStage implements StageKey {
        REPAIR_GOLEM,
        END;
    }

    private final RepairIronGolemConfig config;

    @Nullable
    private final IronGolem targetGolem;
    private int remainingRepairAttempts;
    private boolean repairedGolem;

    public RepairIronGolemBehavior(@Nonnull RepairIronGolemConfig config,
                                   @Nonnull BehaviorSupport support,
                                   @Nullable IronGolem targetGolem) {
        super(log, support, config.experienceReward());

        this.config = config;
        this.targetGolem = targetGolem;

        this.preconditions.add(ICondition.named("Target iron golem needs repair",
                villager -> villager != null && this.getTargetGolemNeedingRepair(villager.level()) != null));

        this.initializeStateMachine(this.createControlStep(), RepairStage.END);
    }

    protected StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("RepairIronGolemBehavior")
                .initialStage(RepairStage.REPAIR_GOLEM)
                .stageStepMap(Map.of(RepairStage.REPAIR_GOLEM, this.createRepairStep()))
                .nextStage(RepairStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    private BehaviorStep<BaseVillager> createRepairStep() {
        TimeBasedStep<BaseVillager> repairTick = TimeBasedStep.<BaseVillager>builder()
                .withTickable(ClockTicks.of(RepairIronGolemAnimations.REPAIR_DURATION_TICKS).asTickable())
                .onStart(ctx -> {
                    ctx.getInitiator().triggerMotion(AnimationArchetype.REPAIR_IRON_GOLEM);
                    ctx.getInitiator().setHeldItem(ItemRegistry.HAMMER.get().getDefaultInstance());
                    ctx.getInitiator().setOffhandItem(new ItemStack(Items.IRON_INGOT));
                    return StepResult.noOp();
                })
                .addKeyFrame(ClockTicks.of(RepairIronGolemAnimations.REPAIR_PEAK_TICK), ctx -> {
                    // Another smith may heal the same golem before this swing lands.
                    IronGolem golem = this.getTargetGolemNeedingRepair(ctx.getLevel());
                    if (golem == null) {
                        this.reportAttemptIfNoRepairLanded(ctx);
                        return StepResult.complete();
                    }

                    if (!ctx.getInitiator().getSettlementsInventory().consumeOrBypassed(Items.IRON_INGOT, 1)) {
                        this.reportAttemptIfNoRepairLanded(ctx);
                        return StepResult.complete();
                    }

                    golem.heal(HEAL_AMOUNT);
                    this.applyProfessionBuff(golem, ctx.getInitiator());
                    this.repairedGolem = true;

                    if (ctx.primaryDeed().isEmpty()) {
                        BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.GOLEM_REPAIRED, null);
                        outcome.markSucceeded();
                        ctx.declarePrimaryDeed(outcome);
                    }

                    Location targetLocation = Location.fromEntity(golem, false);
                    SoundRegistry.REPAIR_IRON_GOLEM.playGlobally(targetLocation, SoundSource.NEUTRAL);
                    ParticleRegistry.repairIronGolem(targetLocation);

                    if (--this.remainingRepairAttempts <= 0) {
                        return StepResult.complete();
                    }
                    return StepResult.transition(RepairStage.REPAIR_GOLEM);
                })
                .build();

        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(CLOSE_ENOUGH_DISTANCE)
                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 1))
                .actionStep(repairTick)
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        IronGolem golem = this.getTargetGolemNeedingRepair(world);
        if (golem == null) {
            this.reportFailedAttemptAndRequestStop(context, "Target iron golem no longer needs repair or is unavailable");
            return;
        }
        if (!villager.getNavigationManager().canReach(Location.fromEntity(golem, false), 1)) {
            this.reportFailedAttemptAndRequestStop(context, "Target iron golem is unreachable");
            return;
        }

        Expertise expertise = villager.getMinecraftEntity().getExpertise();
        int maxAttempts = this.config.expertiseRepairLimit().getOrDefault(expertise.getConfigName(), DEFAULT_REPAIR_ATTEMPTS);
        VillagerInventory inventory = villager.getSettlementsInventory();
        this.remainingRepairAttempts = inventory.requirementsBypassed()
                ? maxAttempts
                : Math.min(maxAttempts, inventory.count(Items.IRON_INGOT));
        if (this.remainingRepairAttempts <= 0) {
            this.reportFailedAttemptAndRequestStop(context, "No iron ingots available at behavior start");
            return;
        }
        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromEntity(golem)));
    }

    @Override
    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        if (this.getTargetGolemNeedingRepair(world) != null) {
            return true;
        }

        this.reportAttemptIfNoRepairLanded(context);
        return false;
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        if (this.repairedGolem) {
            this.rewardExperience(villager);
        }

        villager.getNavigationManager().stop();
        villager.clearHeldItem();
        villager.clearOffhandItem();
        villager.setMotion(AnimationArchetype.NONE);
        this.remainingRepairAttempts = 0;
        this.repairedGolem = false;
    }

    /**
     * Reward the repaired golem with a buff tied to the smith's trade, so a golem kept in service
     * visibly benefits from its caretaker's specialty. Potency scales with the smith's expertise.
     */
    private void applyProfessionBuff(@Nonnull IronGolem golem, @Nonnull BaseVillager villager) {
        Holder<MobEffect> effect = resolveBuffEffect(villager.getProfession());
        if (effect == null) {
            return;
        }

        int amplifier = resolveBuffAmplifier(villager.getMinecraftEntity().getExpertise().getLevel());
        golem.addEffect(new MobEffectInstance(effect, BUFF_DURATION_TICKS, amplifier, false, true));
    }

    @Nullable
    private static Holder<MobEffect> resolveBuffEffect(@Nonnull VillagerProfessionKey profession) {
        // Only smithing trades repair golems
        if (VillagerProfessionKey.ARMORER.equals(profession)) {
            return MobEffects.DAMAGE_RESISTANCE;
        }
        if (VillagerProfessionKey.WEAPONSMITH.equals(profession)) {
            return MobEffects.DAMAGE_BOOST;
        }
        if (VillagerProfessionKey.TOOLSMITH.equals(profession)) {
            return MobEffects.MOVEMENT_SPEED;
        }
        return null;
    }

    private static int resolveBuffAmplifier(int expertiseLevel) {
        // Novice/apprentice grant level I, journeyman/expert level II, master level III.
        if (expertiseLevel >= Expertise.MASTER.getLevel()) {
            return 2;
        }
        if (expertiseLevel >= Expertise.JOURNEYMAN.getLevel()) {
            return 1;
        }
        return 0;
    }

    @Nullable
    private IronGolem getTargetGolemNeedingRepair(@Nonnull Level level) {
        IronGolem golem = this.targetGolem;
        return golem != null && golem.level() == level && needsRepair(golem, this.config) ? golem : null;
    }

    private void reportFailedAttemptAndRequestStop(@Nonnull BehaviorContext<BaseVillager> context, @Nonnull String reason) {
        context.reportAttemptFailed();
        this.requestStop(reason);
    }

    private void reportAttemptIfNoRepairLanded(BehaviorContext<BaseVillager> context) {
        if (!this.repairedGolem) {
            context.reportAttemptFailed();
        }
    }

    /**
     * Whether the golem is alive and below the configured health fraction that counts as damaged.
     */
    public static boolean needsRepair(@Nonnull IronGolem golem, @Nonnull RepairIronGolemConfig config) {
        return golem.isAlive() && golem.getHealth() < golem.getMaxHealth() * config.repairHpPercentage();
    }

}
