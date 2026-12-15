package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals;

import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.workflow.staged.StagedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorOutcome;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.TargetQueries;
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
import dev.breezes.settlements.domain.ai.conditions.PerceivedEntityExistsCondition;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.perception.PerceivedEntities;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.animation.AnimationArchetype;
import dev.breezes.settlements.domain.animation.InteractAnimations;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.domain.inventory.VillagerInventory;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.entities.cats.SettlementsCat;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.CustomLog;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@CustomLog(topic = "behavior")
public class TameCatBehavior extends VillagerStateMachineBehavior {

    private static final ResourceLocation COD_ID = ResourceLocation.withDefaultNamespace("cod");

    private static final double TAME_SUCCESS_CHANCE = 0.33;
    private static final int MAX_TAME_ATTEMPTS = 5;

    private enum TameStage implements StageKey {
        TAME_CAT,
        END;
    }

    private final TameCatConfig config;

    private int attemptsRemaining;
    private boolean shouldRewardExperience;

    public TameCatBehavior(TameCatConfig config,
                           BehaviorSupport support) {
        super(log, support, config.experienceReward());

        this.config = config;

        this.attemptsRemaining = 0;
        this.shouldRewardExperience = false;

        this.preconditions.add(PerceivedEntityExistsCondition.<BaseVillager, Cat>builder()
                .entityType(Cat.class)
                .filter((villager, cat) -> !cat.isTame())
                .completionRange(2)
                .build());

        // Precondition: has at least one cod
        this.preconditions.add(support.getDemandSignalService().requireItem(new ItemMatch.ItemRef(COD_ID), 1, 50, this.getClass().getSimpleName()));

        this.preconditions.add(ICondition.named("OwnershipBelowLimit", villager -> {
            Expertise expertise = villager.getExpertise();
            int limit = this.config.expertiseCatLimit().getOrDefault(expertise.getConfigName(), 1);

            return countOwnedCats(villager) < limit;
        }));

        this.initializeStateMachine(this.createControlStep(), TameStage.END);
    }

    protected StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("TameCatBehavior")
                .initialStage(TameStage.TAME_CAT)
                .stageStepMap(Map.of(TameStage.TAME_CAT, this.createTameCatStep()))
                .nextStage(TameStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    private BehaviorStep<BaseVillager> createTameCatStep() {
        TimeBasedStep<BaseVillager> attemptStep = TimeBasedStep.<BaseVillager>builder()
                .withTickable(ClockTicks.seconds(1).asTickable())
                .onStart(ctx -> {
                    this.attemptsRemaining = Math.max(0, this.attemptsRemaining - 1);
                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    ctx.getInitiator().setHeldItem(Items.COD.getDefaultInstance());
                    return StepResult.noOp();
                })
                .addKeyFrame(ClockTicks.of(InteractAnimations.INTERACT_DURATION_TICKS), ctx -> {
                    Optional<Cat> catOptional = this.getTargetCat(ctx);
                    if (catOptional.isEmpty()) {
                        return StepResult.complete();
                    }
                    Cat cat = catOptional.get();

                    if (cat.isTame()) {
                        return StepResult.complete();
                    }

                    // Consume a cod for each attempt
                    if (!ctx.getInitiator().getMinecraftEntity().getSettlementsInventory().consumeOrBypassed(Items.COD, 1)) {
                        return StepResult.complete();
                    }

                    Location catLoc = Location.fromEntity(cat, false);
                    if (RandomUtil.chance(TAME_SUCCESS_CHANCE)) {
                        catLoc.displayParticles(ParticleTypes.HEART, 7, 0.4, 0.5, 0.4, 0.01);
                        catLoc.playSound(SoundEvents.CAT_EAT, 0.8f, 1.0f, SoundSource.NEUTRAL);

                        // Convert to a SettlementsCat so it keeps its custom name, and copy the coat variant,
                        // which the conversion does not carry
                        Holder<CatVariant> variant = cat.getVariant();
                        SettlementsCat settlementsCat = cat.convertTo(EntityRegistry.SETTLEMENTS_CAT.get(), true);
                        // The level can refuse the replacement, and a refused cat would hold its bond forever
                        if (settlementsCat == null || !settlementsCat.isAddedToLevel()) {
                            log.error("Failed to convert tamed cat {} into a SettlementsCat", cat.getUUID());
                            return StepResult.fail("cat_not_converted");
                        }
                        settlementsCat.setVariant(variant);
                        settlementsCat.setTame(true, true);
                        settlementsCat.setOwnerUUID(ctx.getInitiator().getMinecraftEntity().getUUID());
                        settlementsCat.applyCollarColor(DyeColor.LIME);
                        this.bondOwnedCat(ctx.getInitiator().getMinecraftEntity(), settlementsCat);
                        this.shouldRewardExperience = true;

                        BehaviorOutcome tameOutcome = BehaviorOutcome.forDeed(WorldEventType.ANIMAL_TAMED, null);
                        tameOutcome.recordDeedDetail("a cat");
                        tameOutcome.putDetailField("animal", "cat");
                        ctx.declarePrimaryDeed(tameOutcome);

                        log.debug("Tamed cat {}, replaced by SettlementsCat {}", cat.getUUID(), settlementsCat.getUUID());
                        return StepResult.complete();
                    }

                    catLoc.displayParticles(ParticleTypes.SMOKE, 6, 0.35, 0.5, 0.35, 0.01);
                    log.debug("Failed to tame cat {}", cat.getUUID());
                    return StepResult.noOp();
                })
                .onEnd(ctx -> {
                    ctx.getInitiator().clearHeldItem();

                    if (this.attemptsRemaining > 0) {
                        Optional<Cat> target = this.getTargetCat(ctx);
                        if (target.isPresent() && target.get().isAlive() && !target.get().isTame()) {
                            return StepResult.transition(TameStage.TAME_CAT);
                        }
                    }

                    return StepResult.complete();
                })
                .build();

        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(2.5)
                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 2))
                .actionStep(attemptStep)
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        Expertise expertise = villager.getExpertise();
        int limit = this.config.expertiseCatLimit().getOrDefault(expertise.getConfigName(), 1);

        int owned = countOwnedCats(villager);
        if (owned >= limit) {
            this.requestStop("Owned cats %d >= limit %d".formatted(owned, limit));
            return;
        }

        Optional<Cat> chosenCat = this.findClosestReachableUntamedCat(villager);
        if (chosenCat.isEmpty()) {
            this.requestStop("No reachable untamed cats found");
            return;
        }
        context.setState(BehaviorStateType.TARGET, TargetState.of(List.of(Targetable.fromEntity(chosenCat.get()))));
        VillagerInventory inventory = villager.getSettlementsInventory();
        this.attemptsRemaining = inventory.requirementsBypassed()
                ? MAX_TAME_ATTEMPTS
                : Math.min(MAX_TAME_ATTEMPTS, inventory.count(Items.COD));
        if (this.attemptsRemaining <= 0) {
            this.requestStop("No cod available at behavior start");
            return;
        }
        this.shouldRewardExperience = false;
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        if (this.shouldRewardExperience) {
            this.rewardExperience(villager);
        }

        villager.clearHeldItem();
        villager.setMotion(AnimationArchetype.NONE);
        this.shouldRewardExperience = false;
    }

    private Optional<Cat> getTargetCat(@Nonnull BehaviorContext<BaseVillager> context) {
        return TargetQueries.firstEntity(context, EntityType.CAT, Cat.class);
    }

    private Optional<Cat> findClosestReachableUntamedCat(@Nonnull BaseVillager villager) {
        return villager.getSettlementsBrain()
                .getMemory(MemoryTypeRegistry.NEARBY_SENSED_ENTITIES)
                .orElse(PerceivedEntities.empty())
                .closest(Cat.class, cat -> !cat.isTame()
                        && villager.getNavigationManager().canReach(Location.fromEntity(cat, false), 2), villager);
    }

    // Counts bonds, so a cat that is out of view or unloaded still counts and a dead one never does
    private static int countOwnedCats(@Nonnull BaseVillager villager) {
        if (!(villager.level() instanceof ServerLevel serverLevel)) {
            return 0;
        }
        return PetOwnershipSavedData.get(serverLevel).countOf(villager.getUUID(), EntityRegistry.SETTLEMENTS_CAT.get());
    }

    private void bondOwnedCat(@Nonnull BaseVillager villager, @Nonnull SettlementsCat cat) {
        if (!(villager.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PetOwnershipSavedData.get(serverLevel).bond(cat.getUUID(), villager.getUUID(), cat.getType());
    }

}
