package dev.breezes.settlements.application.ai.behavior.usecases.villager.scavenge;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

@BehaviorConfig(name = "scavenge", type = ConfigurationType.BEHAVIOR)
public record ScavengeConfig(
        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_forage_budget",
                description = "Map of villager expertise level to the number of distinct flora clumps foraged per activation.",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "3"),
                        @MapEntry(key = "apprentice", value = "4"),
                        @MapEntry(key = "journeyman", value = "4"),
                        @MapEntry(key = "expert", value = "5"),
                        @MapEntry(key = "master", value = "6")
                })
        Map<String, Integer> expertiseForageBudget,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 1,
                min = 0)
        int experienceReward
) {

}
