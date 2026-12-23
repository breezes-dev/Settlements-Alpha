package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.naming;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.doubles.DoubleConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "name_pet", type = ConfigurationType.BEHAVIOR)
public record NamePetConfig(
        @DoubleConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "naming_chance",
                description = "Chance (0-1) that a villager wants to name a pet, decided once for each pet. Changing it does not affect pets already decided on.",
                defaultValue = 0.5,
                min = 0.0,
                max = 1.0)
        double namingChance,

        @DoubleConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "rare_name_chance",
                description = "Chance (0-1) that a pet is given one of the rare names of its kind instead of an everyday one",
                defaultValue = 0.05,
                min = 0.0,
                max = 1.0)
        double rareNameChance,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 2,
                min = 0)
        int experienceReward
) {

}
