package dev.breezes.settlements.application.ai.behavior.usecases.villager.farming;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "harvest_sugar_cane", type = ConfigurationType.BEHAVIOR)
public record HarvestSugarCaneConfig(
        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "max_harvest_blocks",
                description = "Maximum sugar cane blocks to directly harvest from a single column",
                defaultValue = 10,
                min = 1,
                max = 64)
        int maxHarvestBlocks,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 1,
                min = 0)
        int experienceReward
) {

}
