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
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.NavigateToTargetStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.StayCloseStep;
import dev.breezes.settlements.bootstrap.registry.sounds.SoundRegistry;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.healing.HealingPotionTier;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.domain.world.location.Vector;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.CustomLog;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@CustomLog(topic = "behavior")
public class ThrowPotionsBehavior extends VillagerStateMachineBehavior {

    private static final double CLOSE_ENOUGH_DISTANCE = 4;

    private enum ThrowStage implements StageKey {
        THROW_POTION,
        END;
    }

    private final HealingScanner scanner;

    @Nullable
    private final LivingEntity target;
    @Nullable
    private HealingPotionTier tier;

    /**
     * @param target the recipient the rule selected; the behavior never searches for another
     */
    public ThrowPotionsBehavior(@Nonnull ThrowPotionsConfig config,
                                @Nonnull BehaviorSupport support,
                                @Nonnull HealingScanner scanner,
                                @Nullable LivingEntity target) {
        super(log, support, config.experienceReward());
        this.scanner = scanner;
        this.target = target;

        this.preconditions.add(ICondition.named("Selected target is an eligible recipient and a potion can be supplied",
                healer -> healer != null
                        && this.target != null
                        && this.scanner.isEligibleRecipient(healer, this.target)
                        && this.scanner.chooseTier(healer, this.target) != null));

        this.initializeStateMachine(this.createControlStep(), ThrowStage.END);
    }

    protected StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("ThrowPotionsBehavior")
                .initialStage(ThrowStage.THROW_POTION)
                .stageStepMap(Map.of(ThrowStage.THROW_POTION, this.createThrowStep()))
                .nextStage(ThrowStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    private BehaviorStep<BaseVillager> createThrowStep() {
        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(CLOSE_ENOUGH_DISTANCE)
                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 3))
                .actionStep(ctx -> {
                    BaseVillager villager = ctx.getInitiator().getMinecraftEntity();
                    if (this.target == null || this.tier == null) {
                        return StepResult.fail("target_or_tier_missing");
                    }

                    // TODO: recheck the target's potion need before launch; another healer may have treated it during approach.
                    ItemStack potion = this.takePotionToThrow(villager, this.tier);
                    if (potion == null) {
                        return StepResult.fail("potion_supply_gone");
                    }

                    Location location = Location.fromEntity(villager, true);
                    SoundRegistry.THROW_POTION.playGlobally(location, SoundSource.NEUTRAL);

                    ThrownPotion potionEntity = new ThrownPotion(villager.level(), villager);
                    potionEntity.setItem(potion);
                    potionEntity.setXRot(potionEntity.getXRot() + 20.0F);

                    Vector direction = villager.getLocation().getDirectionTo(Location.fromEntity(this.target, true));
                    potionEntity.shoot(direction.getX(), direction.getY(), direction.getZ(), 1, 4.0F);

                    villager.level().addFreshEntity(potionEntity);
                    // Launch is the effect; the splash is not tracked.
                    ctx.reportEffectCommitted();
                    villager.clearHeldItem();
                    this.rewardExperience(villager);

                    BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.POTION_THROWN, null);
                    // Only record target UUID when the recipient is a villager; players get "someone" rendering
                    if (this.target instanceof Villager) {
                        outcome.recordTargetedDeed(this.target.getUUID());
                    } else {
                        outcome.markSucceeded();
                    }
                    ctx.declarePrimaryDeed(outcome);

                    return StepResult.complete();
                })
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        LivingEntity selectedTarget = this.target;
        if (selectedTarget == null) {
            context.reportAttemptFailed();
            this.requestStop("No target was selected");
            return;
        }

        HealingPotionTier chosenTier = this.scanner.chooseTier(villager, selectedTarget);
        if (chosenTier == null) {
            context.reportAttemptFailed();
            this.requestStop("No potion can be supplied");
            return;
        }

        this.tier = chosenTier;
        context.setState(BehaviorStateType.TARGET, TargetState.of(List.of(Targetable.fromEntity(selectedTarget))));
        // The held stack is cosmetic; the potion thrown is committed at launch.
        Optional<ItemStack> heldPotion = this.scanner.findHeldPotion(villager, chosenTier);
        villager.setHeldItem(heldPotion.map(stack -> stack.copyWithCount(1))
                .orElseGet(() -> HealingScanner.createPotion(chosenTier)));
    }

    @Override
    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        // A target that is gone ended the encounter, so nothing is reported and another hurt friendly may be chosen.
        return this.target != null && this.target.isAlive() && this.target.level() == world;
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.getNavigationManager().stop();
        villager.clearHeldItem();
        this.tier = null;
    }

    /**
     * Consumes one potion of the tier from the healer and returns a single copy to launch. With requirements
     * bypassed and none held, returns a new one. Returns null when none is held and requirements are enforced.
     */
    @Nullable
    private ItemStack takePotionToThrow(BaseVillager villager, HealingPotionTier tier) {
        Optional<ItemStack> heldPotion = this.scanner.findHeldPotion(villager, tier);
        if (heldPotion.isPresent()) {
            ItemStack potion = heldPotion.get().copyWithCount(1);
            villager.getSettlementsInventory().consume(heldPotion.get(), 1);
            return potion;
        }
        if (villager.getSettlementsInventory().requirementsBypassed()) {
            return HealingScanner.createPotion(tier);
        }
        return null;
    }

}
