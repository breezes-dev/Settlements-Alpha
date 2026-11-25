package dev.breezes.settlements.application.ai.behavior.usecases.villager.support;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.doubles.DoubleConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

@BehaviorConfig(name = "repair_iron_golem", type = ConfigurationType.BEHAVIOR)
public record RepairIronGolemConfig(
        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_repair_limit",
                description = "Map of villager expertise level to the maximum number of iron golem repair attempts in one session.",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "1"),
                        @MapEntry(key = "apprentice", value = "2"),
                        @MapEntry(key = "journeyman", value = "2"),
                        @MapEntry(key = "expert", value = "3"),
                        @MapEntry(key = "master", value = "5")
                })
        Map<String, Integer> expertiseRepairLimit,

        @DoubleConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "repair_hp_percentage",
                description = "Health percentage threshold to consider the iron golem as damaged",
                defaultValue = 0.90,
                min = 0.0,
                max = 1.0)
        double repairHpPercentage,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 3,
                min = 0)
        int experienceReward
) {

}
