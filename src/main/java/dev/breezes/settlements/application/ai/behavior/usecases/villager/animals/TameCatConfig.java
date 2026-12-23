package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import javax.annotation.Nonnull;
import java.util.Map;

@BehaviorConfig(name = "tame_cat", type = ConfigurationType.BEHAVIOR)
public record TameCatConfig(
        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_cat_limit",
                description = "Map of expertise to the maximum number of cats a villager can own",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "1"),
                        @MapEntry(key = "apprentice", value = "1"),
                        @MapEntry(key = "journeyman", value = "1"),
                        @MapEntry(key = "expert", value = "1"),
                        @MapEntry(key = "master", value = "2")
                })
        Map<String, Integer> expertiseCatLimit,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 2,
                min = 0)
        int experienceReward
) {

    /**
     * How many cats a villager of the expertise can own, which is 1 when the map has no entry for it.
     */
    public int ownershipLimitAt(@Nonnull Expertise expertise) {
        return this.expertiseCatLimit.getOrDefault(expertise.getConfigName(), 1);
    }

}
