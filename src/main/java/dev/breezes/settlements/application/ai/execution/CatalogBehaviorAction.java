package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.behavior.runtime.StateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.runtime.VillagerStateMachineBehavior;
import dev.breezes.settlements.application.ai.behavior.teardown.TeardownObligation;
import dev.breezes.settlements.domain.ai.behavior.contracts.IBehavior;
import dev.breezes.settlements.domain.ai.behavior.model.BehaviorStatus;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.Set;

/**
 * A foreground action for one villager's catalog behavior. It imposes no time limit and lets exceptions propagate.
 */
final class CatalogBehaviorAction implements ForegroundAction {

    private final IBehavior<BaseVillager> behavior;
    private final BaseVillager villager;
    private final BehaviorKey behaviorKey;
    private final BehaviorCategory category;
    private final boolean interruptible;
    private final Set<BehaviorChannel> occupiedChannels;
    private final BehaviorDisplayMetadata displayInfo;

    CatalogBehaviorAction(@Nonnull IBehavior<BaseVillager> behavior,
                          @Nonnull BaseVillager villager,
                          @Nonnull BehaviorPlanningMetadata descriptor,
                          @Nonnull BehaviorDisplayMetadata displayInfo) {
        this.behavior = behavior;
        this.villager = villager;
        this.behaviorKey = descriptor.getKey();
        this.category = descriptor.getCategory();
        this.interruptible = descriptor.isInterruptible();
        this.occupiedChannels = Set.copyOf(descriptor.getRequiredChannels());
        this.displayInfo = displayInfo;
    }

    @Override
    public boolean checkPreconditions() {
        // TODO: evaluate preconditions without spinning up a behavior instance. Every probe builds one just to answer
        //   this check, and replacing that is a major overhaul that belongs in its own change.
        return this.behavior.checkPreconditions(this.villager.level(), this.villager);
    }

    @Override
    public void start() {
        this.behavior.start(this.villager.level(), this.villager);
    }

    @Override
    public void advanceOneTick() {
        this.behavior.tick(1, this.villager.level(), this.villager);
    }

    @Override
    public void stop() {
        if (this.behavior.getStatus() != BehaviorStatus.STOPPED) {
            this.behavior.stop(this.villager.level(), this.villager);
        }
    }

    @Override
    public boolean hasFinished() {
        return this.behavior.getStatus() == BehaviorStatus.STOPPED;
    }

    @Override
    public Set<BehaviorChannel> occupiedChannels() {
        return this.occupiedChannels;
    }

    @Override
    public BehaviorDisplayMetadata displayInfo() {
        return this.displayInfo;
    }

    @Override
    public BehaviorCategory category() {
        return this.category;
    }

    @Override
    public boolean isInterruptible() {
        return this.interruptible;
    }

    @Override
    public double hungerDrainModifier() {
        if (this.behavior.getStatus() == BehaviorStatus.RUNNING
                && this.behavior instanceof VillagerStateMachineBehavior villagerBehavior) {
            return villagerBehavior.getHungerDrainModifier();
        }

        return ForegroundAction.super.hungerDrainModifier();
    }

    @Override
    public boolean takeEffectCommittedReport() {
        return this.behavior instanceof StateMachineBehavior<?> stateMachine
                && stateMachine.takeEffectCommittedReport();
    }

    @Override
    public boolean takeFailedAttemptReport() {
        return this.behavior instanceof StateMachineBehavior<?> stateMachine
                && stateMachine.takeFailedAttemptReport();
    }

    @Override
    public Collection<TeardownObligation> openObligations() {
        if (this.behavior instanceof StateMachineBehavior<?> stateMachine) {
            return stateMachine.openObligations();
        }

        return ForegroundAction.super.openObligations();
    }

    @Override
    public String diagnosticId() {
        return this.behaviorKey.id();
    }

}
