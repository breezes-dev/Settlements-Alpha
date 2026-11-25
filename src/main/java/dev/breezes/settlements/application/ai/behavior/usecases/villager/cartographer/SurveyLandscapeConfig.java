package dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "survey_landscape", type = ConfigurationType.BEHAVIOR)
public record SurveyLandscapeConfig(

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "min_point_distance",
                description = "Minimum horizontal distance (in blocks) from the villager's start position to a valid survey point.",
                defaultValue = 16,
                min = 10,
                max = 256)
        int minPointDistance,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "max_point_distance",
                description = "Maximum horizontal distance (in blocks) from the villager's start position to a valid survey point.",
                defaultValue = 40,
                min = 20,
                max = 512)
        int maxPointDistance,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 2,
                min = 0)
        int experienceReward

) {

    public SurveyLandscapeConfig {
        if (minPointDistance >= maxPointDistance) {
            throw new IllegalArgumentException("minPointDistance must be less than maxPointDistance");
        }
    }

}
