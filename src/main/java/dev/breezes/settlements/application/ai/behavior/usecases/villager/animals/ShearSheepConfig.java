package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

/**
 * Configuration Record for the ShearSheepBehavior.
 * <p>
 * This Record is processed by RecordConfigProcessor at startup to generate
 * the corresponding TOML config file and populate ConfigFactory.
 * <p>
 * DESIGN: Using Java Records provides immutability, type safety, and a clean
 * separation between configuration definition and behavior logic.
 */
@BehaviorConfig(name = "shear_sheep", type = ConfigurationType.BEHAVIOR)
public record ShearSheepConfig(

        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_shear_limit",
                description = "Map of villager expertise level to the maximum number of sheep they can shear in one session.",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "2"),
                        @MapEntry(key = "apprentice", value = "3"),
                        @MapEntry(key = "journeyman", value = "5"),
                        @MapEntry(key = "expert", value = "7"),
                        @MapEntry(key = "master", value = "10")
                })
        Map<String, Integer> expertiseShearLimit,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 2,
                min = 0)
        int experienceReward) {

}
