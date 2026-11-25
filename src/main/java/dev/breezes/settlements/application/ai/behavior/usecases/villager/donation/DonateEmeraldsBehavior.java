package dev.breezes.settlements.application.ai.behavior.usecases.villager.donation;

import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.workflow.staged.StagedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorOutcome;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.TargetState;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.targets.Targetable;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StageKey;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StepResult;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.NavigateToTargetStep;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.concrete.StayCloseStep;
import dev.breezes.settlements.application.economy.VillagerWallet;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.ai.navigation.NavigationType;
import dev.breezes.settlements.domain.ai.worldevent.EventOutcome;
import dev.breezes.settlements.domain.ai.worldevent.WorldEventType;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.CustomLog;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;

/**
 * A solvent villager walks up to the destitute neighbor and gifts a few emeralds.
 * TODO: reuse the trading animation for gifting emeralds
 */
@CustomLog(topic = "behavior")
public final class DonateEmeraldsBehavior extends VillagerStateMachineBehavior {

    public enum Stage implements StageKey {
        APPROACH,
        GIFT,
        WALK_AWAY,
        CLOSED,
    }

    private static final double CLOSE_ENOUGH_DISTANCE = 2.5D;
    private static final int NAVIGATION_COMPLETION_DISTANCE = 2;
    private static final int APPROACH_TIMEOUT_TICKS = ClockTicks.seconds(15).getTicksAsInt();

    private final DonationConfig config;
    private final DonationScanner scanner;
    private final DonationPresenter presenter;
    private final VillagerWallet wallet;

    @Nullable
    private final BaseVillager recipient;

    /**
     * @param recipient the villager a rule selected to receive the gift
     */
    public DonateEmeraldsBehavior(@Nonnull DonationConfig config,
                                  @Nonnull BehaviorSupport support,
                                  @Nonnull DonationScanner scanner,
                                  @Nonnull DonationPresenter presenter,
                                  @Nonnull VillagerWallet wallet,
                                  @Nullable BaseVillager recipient) {
        super(log, support);
        this.config = config;
        this.scanner = scanner;
        this.presenter = presenter;
        this.wallet = wallet;
        this.recipient = recipient;

        this.preconditions.add(ICondition.named("recipient is eligible",
                donor -> donor != null && this.recipient != null && this.scanner.isEligibleRecipient(donor, this.recipient)));
        this.preconditions.add(ICondition.named("generosity roll", this::rollGenerosity));

        this.initializeStateMachine(this.createControlStep(), Stage.CLOSED);
    }

    @Override
    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull BaseVillager villager,
                                   @Nonnull BehaviorContext<BaseVillager> context) {
        // Stay silent unless the GIFT stage actually transfers and declares the real deed
        context.declarePrimaryDeed(BehaviorOutcome.silent());

        BaseVillager selectedRecipient = this.recipient;
        if (selectedRecipient == null) {
            context.reportAttemptFailed();
            this.requestStop("No recipient was selected");
            return;
        }

        context.setState(BehaviorStateType.TARGET, TargetState.of(Targetable.fromEntity(selectedRecipient)));
        villager.setHeldItem(new ItemStack(Items.EMERALD));
    }

    @Override
    protected void onBehaviorStop(@Nonnull Level world, @Nonnull BaseVillager villager) {
        villager.getNavigationManager().stop();
        villager.clearHeldItem();
    }

    private boolean rollGenerosity(@Nonnull BaseVillager donor) {
        double charisma = donor.getGenetics().getGeneValue(GeneType.CHARISMA);
        double chance = DonationAmountCalculator.chance(charisma, this.config.baseChance(), this.config.chanceImpact());
        return RandomUtil.chance(chance);
    }

    private StagedStep<BaseVillager> createControlStep() {
        return StagedStep.<BaseVillager>builder()
                .name("DonateEmeraldsBehavior")
                .initialStage(Stage.APPROACH)
                .stageStepMap(Map.of(
                        Stage.APPROACH, StayCloseStep.<BaseVillager>builder()
                                .closeEnoughDistance(CLOSE_ENOUGH_DISTANCE)
                                .navigateStep(NavigateToTargetStep.<BaseVillager>builder()
                                        .navigationType(NavigationType.WALK)
                                        .completionDistance(NAVIGATION_COMPLETION_DISTANCE)
                                        .build())
                                .actionStep(this::onArrivedAtRecipient)
                                .timeoutTicks(APPROACH_TIMEOUT_TICKS)
                                .build(),
                        Stage.GIFT, this::gift,
                        Stage.WALK_AWAY, this::walkAway
                ))
                .nextStage(Stage.CLOSED)
                .build();
    }

    private StepResult onArrivedAtRecipient(@Nonnull BehaviorContext<BaseVillager> context) {
        return StepResult.transition(Stage.GIFT);
    }

    private StepResult gift(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager donor = context.getInitiator().getMinecraftEntity();
        BaseVillager selectedRecipient = this.recipient;
        // Someone may have lifted the recipient above the floor, or the donor may have spent its reserve, since the approach began
        if (selectedRecipient == null || !this.scanner.isEligibleRecipient(donor, selectedRecipient)) {
            return StepResult.fail("recipient_ineligible");
        }

        int cap = DonationAmountCalculator.cap(this.config.floor(), this.wallet.getBalance(selectedRecipient),
                this.wallet.getBalance(donor), this.scanner.comfortOf(donor));
        int amount = DonationAmountCalculator.pick(cap, this.config.minDonation());
        this.wallet.transfer(donor, selectedRecipient, amount);
        context.reportEffectCommitted();
        this.presenter.presentGift(donor, selectedRecipient, amount, donor.level().getGameTime());

        BehaviorOutcome outcome = BehaviorOutcome.forDeed(WorldEventType.EMERALDS_DONATED, null);
        outcome.recordSocialOutcome(selectedRecipient.getUUID(), null, EventOutcome.SUCCESS, amount + " emeralds", null);
        outcome.putDetailField("count", String.valueOf(amount));
        context.declarePrimaryDeed(outcome);

        return StepResult.transition(Stage.WALK_AWAY);
    }

    private StepResult walkAway(@Nonnull BehaviorContext<BaseVillager> context) {
        BaseVillager donor = context.getInitiator().getMinecraftEntity();
        donor.clearHeldItem();
        return StepResult.complete();
    }

}
