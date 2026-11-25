package dev.breezes.settlements.application.ai.behavior.usecases.villager.farming;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

@BehaviorConfig(name = "harvest_honeycomb", type = ConfigurationType.BEHAVIOR)
public record HarvestHoneycombConfig(

        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_harvest_limit",
                description = "Map of villager expertise level to the maximum number of honeycomb harvests in one session.",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "2"),
                        @MapEntry(key = "apprentice", value = "4"),
                        @MapEntry(key = "journeyman", value = "6"),
                        @MapEntry(key = "expert", value = "8"),
                        @MapEntry(key = "master", value = "10")
                })
        Map<String, Integer> expertiseHarvestLimit,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 2,
                min = 0)
        int experienceReward
) {

}
