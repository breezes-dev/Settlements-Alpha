package dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.cleancauldron;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "clean_cauldron", type = ConfigurationType.BEHAVIOR)
public record CleanCauldronConfig(
        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 1,
                min = 0)
        int experienceReward
) {

}
