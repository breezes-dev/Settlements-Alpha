package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.milking;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

@BehaviorConfig(name = "milk_cow", type = ConfigurationType.BEHAVIOR)
public record MilkCowConfig(

        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_milk_limit",
                description = "Map of villager expertise level to the maximum number of milk buckets produced in one session.",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "1"),
                        @MapEntry(key = "apprentice", value = "1"),
                        @MapEntry(key = "journeyman", value = "2"),
                        @MapEntry(key = "expert", value = "2"),
                        @MapEntry(key = "master", value = "3")
                })
        Map<String, Integer> expertiseMilkLimit,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 1,
                min = 0)
        int experienceReward) {

}
