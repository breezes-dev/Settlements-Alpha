package dev.breezes.settlements.application.ai.behavior.usecases.villager.farming;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

@BehaviorConfig(name = "harvest_ore", type = ConfigurationType.BEHAVIOR)
public record HarvestOreConfig(
        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_harvest_limit",
                description = "Map of villager expertise level to the maximum number of ore harvests in one session.",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "4"),
                        @MapEntry(key = "apprentice", value = "5"),
                        @MapEntry(key = "journeyman", value = "7"),
                        @MapEntry(key = "expert", value = "10"),
                        @MapEntry(key = "master", value = "15")
                })
        Map<String, Integer> expertiseHarvestLimit,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 1,
                min = 0)
        int experienceReward
) {

}