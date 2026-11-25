package dev.breezes.settlements.application.ai.behavior.runtime;

import dev.breezes.settlements.infrastructure.config.annotations.GeneralConfig;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.logging.ILogger;
import lombok.Getter;

import javax.annotation.Nonnull;

@Getter
public abstract class VillagerStateMachineBehavior extends StateMachineBehavior<BaseVillager> {

    private final BehaviorSupport support;
    private final int experienceReward;

    protected VillagerStateMachineBehavior(@Nonnull ILogger log, @Nonnull BehaviorSupport support) {
        this(log, support, 0);
    }

    protected VillagerStateMachineBehavior(@Nonnull ILogger log,
                                           @Nonnull BehaviorSupport support,
                                           int experienceReward) {
        super(log);
        this.support = support;
        this.experienceReward = experienceReward;
    }

    public double getHungerDrainModifier() {
        return 1.0;
    }

    protected final void rewardExperience(@Nonnull BaseVillager villager) {
        if (GeneralConfig.disableNaturalExperienceGain || this.experienceReward <= 0) {
            return;
        }

        villager.gainExperience(this.experienceReward);
    }

}
