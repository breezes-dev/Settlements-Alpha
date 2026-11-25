package dev.breezes.settlements.application.ai.behavior.usecases.villager.smelting.blastore;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.floats.FloatConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "blast_ore", type = ConfigurationType.BEHAVIOR)
public record BlastOreConfig(
        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 1,
                min = 0)
        int experienceReward,

        @FloatConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "explosion_chance",
                description = "Probability (0-1) that a completed blast misfires into a cosmetic soot puff",
                defaultValue = 0.05F,
                min = 0.0F,
                max = 1.0F)
        float explosionChance,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "daze_duration_seconds",
                description = "How long the villager stays dazed after a misfire (in seconds)",
                defaultValue = 5,
                min = 1)
        int dazeDurationSeconds
) {

}
