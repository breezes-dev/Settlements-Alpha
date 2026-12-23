package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.naming;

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
import dev.breezes.settlements.application.ui.bubble.BubbleChannel;
import dev.breezes.settlements.application.ui.bubble.BubbleMessage;
import dev.breezes.settlements.application.ui.bubble.BubbleSegment;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.animation.AnimationArchetype;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.minecraft.data.naming.PetNamePoolDataManager;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPet;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.text.TranslatableNameComponents;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.CustomLog;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Tries out names on one nameless pet of the villager's own.
 * The pet may turn down a first name before it accepts one. Accepting spends a name tag.
 */
@CustomLog(topic = "behavior")
public class NamePetBehavior extends VillagerStateMachineBehavior {

    // The pet answers halfway, which leaves time to read the guess before it and to see the reaction after it
    private static final ClockTicks ANSWER_DELAY = ClockTicks.seconds(1.5);
    private static final ClockTicks REACTION_DURATION = ClockTicks.seconds(1.5);

    private static final double WRONG_GUESS_CHANCE = 0.5D;

    private static final String BUBBLE_OWNER_KEY = "behavior:name_pet";

    private enum NamingStage implements StageKey {
        GUESS,
        NAMED,
        END;
    }

    private final NamePetConfig config;
    private final PetNamePoolDataManager petNames;

    @Nullable
    private final LivingEntity pet;

    /**
     * The names to try in order, the last of which the pet accepts.
     */
    private List<TranslatableName> guesses = List.of();
    private int guessIndex;
    private boolean petNamed;

    /**
     * @param pet the pet the rule selected; the behavior never searches for another
     */
    public NamePetBehavior(@Nonnull NamePetConfig config,
                           @Nonnull BehaviorSupport support,
                           @Nonnull PetNamePoolDataManager petNames,
                           @Nullable LivingEntity pet) {
        super(log, support, config.experienceReward());
        this.config = config;
        this.petNames = petNames;
        this.pet = pet;

        this.preconditions.add(ICondition.named("Selected pet is nameless and the villager's own",
                villager -> villager != null && this.pet != null && isNamelessPetOf(villager, this.pet)));
        this.preconditions.add(ICondition.named("Has a name tag",
                villager -> villager != null
                        && villager.getSettlementsInventory().containsOrBypassed(Items.NAME_TAG)));

        this.initializeStateMachine(this.createControlStep(), NamingStage.END);
    }

    private StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("NamePetBehavior")
                .initialStage(NamingStage.GUESS)
                .stageStepMap(Map.of(
                        NamingStage.GUESS, this.createGuessStep(),
                        NamingStage.NAMED, TimeBasedStep.<BaseVillager>builder()
                                .withTickable(REACTION_DURATION.asTickable())
                                .onEnd(ctx -> StepResult.transition(NamingStage.END))
                                .build()))
                .nextStage(NamingStage.END)
                .onEnd(ctx -> StepResult.noOp())
                .build();
    }

    private BehaviorStep<BaseVillager> createGuessStep() {
        TimeBasedStep<BaseVillager> guessStep = TimeBasedStep.<BaseVillager>builder()
                .withTickable(ClockTicks.of(ANSWER_DELAY.getTicks() + REACTION_DURATION.getTicks()).asTickable())
                .onStart(ctx -> {
                    ctx.getInitiator().triggerMotion(AnimationArchetype.INTERACT);
                    this.showGuess(ctx.getInitiator());
                    return StepResult.noOp();
                })
                .addKeyFrame(ANSWER_DELAY, this::answerGuess)
                .onEnd(ctx -> StepResult.transition(NamingStage.GUESS))
                .build();

        return StayCloseStep.<BaseVillager>builder()
                .closeEnoughDistance(2.0)
                .navigateStep(new NavigateToTargetStep<>(NavigationType.WALK, 1))
                .actionStep(guessStep)
                .build();
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        this.petNamed = false;
        this.guessIndex = 0;
        this.guesses = this.pet == null ? List.of() : this.drawGuesses(this.pet);
        if (this.guesses.isEmpty()) {
            context.reportAttemptFailed();
            this.requestStop("No pet was selected, or its kind has no names");
            return;
        }

        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromEntity(this.pet)));
        context.setState(BehaviorStateType.LOOK_TARGET, LookState.ofEntity(this.pet));
        villager.setHeldItem(Items.NAME_TAG.getDefaultInstance());
    }

    @Override
    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        if (this.petNamed || (this.pet != null && isNamelessPetOf(villager, this.pet))) {
            return true;
        }

        context.reportAttemptFailed();
        return false;
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        if (this.petNamed) {
            this.rewardExperience(villager);
        }

        villager.getNavigationManager().stop();
        villager.clearHeldItem();
        villager.setMotion(AnimationArchetype.NONE);
        villager.removeBubbleByOwner(BubbleChannel.BEHAVIOR, BUBBLE_OWNER_KEY);
        this.petNamed = false;
    }

    /**
     * Returns whether the entity is a living pet that the villager owns, in the villager's level, and has no name.
     */
    public static boolean isNamelessPetOf(@Nonnull BaseVillager villager, @Nonnull LivingEntity entity) {
        return entity instanceof VillagerPet villagerPet
                && villager.getUUID().equals(villagerPet.getOwnerUUID())
                && entity.isAlive()
                && entity.level() == villager.level()
                && !entity.hasCustomName();
    }

    /**
     * Returns the names to try on the pet, ending with the one it accepts, or an empty list when its kind has no names.
     */
    private List<TranslatableName> drawGuesses(LivingEntity pet) {
        ResourceLocation petTypeId = BuiltInRegistries.ENTITY_TYPE.getKey(pet.getType());
        Optional<TranslatableName> acceptedName = this.petNames.poolFor(petTypeId)
                .pickName(this.config.rareNameChance(), RandomUtil.RANDOM);
        if (acceptedName.isEmpty()) {
            return List.of();
        }

        List<TranslatableName> names = new ArrayList<>();
        if (RandomUtil.chance(WRONG_GUESS_CHANCE)) {
            // A pet never turns down a name its own kind can have
            RandomUtil.choice(this.petNames.everydayNamesOnlyOtherKindsHave(petTypeId)).ifPresent(names::add);
        }
        names.add(acceptedName.get());
        return names;
    }

    private void showGuess(BaseVillager villager) {
        villager.upsertBubble(BubbleChannel.BEHAVIOR, BUBBLE_OWNER_KEY, BubbleMessage.builder()
                .priority(10)
                // Outlasts the guess, which pauses while the villager follows a pet that walks off
                .ttl(ClockTicks.seconds(30))
                .sourceType("name_pet")
                .segments(List.of(BubbleSegment.Translatable.builder()
                        .key("bubble.settlements.pet_name_guess")
                        .args(List.of(this.guesses.get(this.guessIndex)))
                        .color(ChatFormatting.BLACK)
                        .bold(false)
                        .scale(0.85F)
                        .build()))
                .build());
    }

    private StepResult answerGuess(BehaviorContext<BaseVillager> context) {
        LivingEntity pet = this.pet;
        if (!(pet instanceof VillagerPet villagerPet)) {
            return StepResult.fail("no_pet");
        }

        Location petLocation = Location.fromEntity(pet, false);
        if (this.guessIndex < this.guesses.size() - 1) {
            this.guessIndex++;
            petLocation.playSound(villagerPet.getAnnoyedSound(), 0.6F, 1.0F, SoundSource.NEUTRAL);
            petLocation.displayParticles(ParticleTypes.SMOKE, 6, 0.35, 0.5, 0.35, 0.01);
            return StepResult.noOp();
        }

        // The villager can have sold or stowed the tag since the rule saw it
        if (!context.getInitiator().getSettlementsInventory().consumeOrBypassed(Items.NAME_TAG, 1)) {
            return StepResult.fail("no_name_tag");
        }

        TranslatableName name = this.guesses.getLast();
        pet.setCustomName(TranslatableNameComponents.componentOf(name));
        this.petNamed = true;

        // Shown directly, since a pet that was petted moments ago would not react to being petted again
        petLocation.playSound(villagerPet.getPettingSound(), 0.6F, 1.0F, SoundSource.NEUTRAL);
        petLocation.displayParticles(ParticleTypes.HEART, 7, 0.4, 0.5, 0.4, 0.01);

        context.reportEffectCommitted();
        BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.ANIMAL_NAMED, null);
        outcome.recordDeedDetail(name.text());
        context.declarePrimaryDeed(outcome);
        return StepResult.transition(NamingStage.NAMED);
    }

}
