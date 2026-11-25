package dev.breezes.settlements.application.ai.behavior.usecases.villager.mason;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.doubles.DoubleConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

@BehaviorConfig(name = "excavate_substrate", type = ConfigurationType.BEHAVIOR)
public record ExcavateSubstrateConfig(
        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_harvest_limit",
                description = "Map of villager expertise level to the maximum number of loose-ground shovel digs in one session.",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "2"),
                        @MapEntry(key = "apprentice", value = "2"),
                        @MapEntry(key = "journeyman", value = "3"),
                        @MapEntry(key = "expert", value = "3"),
                        @MapEntry(key = "master", value = "4")
                })
        Map<String, Integer> expertiseHarvestLimit,

        @DoubleConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "bare_handed_nugget_chance",
                description = "Chance per dig of finding a single iron nugget by hand when no iron shovel is held.",
                defaultValue = 0.75,
                min = 0.0,
                max = 1.0)
        double bareHandedNuggetChance,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 2,
                min = 0)
        int experienceReward
) {

}
