package dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.Map;

/**
 * Configuration for the cleric's alchemical slime summon ritual.
 */
@BehaviorConfig(name = "summon_alchemical_slime", type = ConfigurationType.BEHAVIOR)
public record SummonAlchemicalSlimeConfig(
        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_slime_limit",
                description = "Map of expertise to the maximum number of alchemical slimes a cleric can own. "
                        + "An expertise with 0 never summons. An expertise missing from the map allows 0",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "0"),
                        @MapEntry(key = "apprentice", value = "0"),
                        @MapEntry(key = "journeyman", value = "1"),
                        @MapEntry(key = "expert", value = "1"),
                        @MapEntry(key = "master", value = "2")
                })
        Map<String, Integer> expertiseSlimeLimit,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 3,
                min = 0)
        int experienceReward
) {

    /**
     * Creates a summon ritual configuration with validated limits and experience reward.
     *
     * @throws NullPointerException     if the expertise limit map or any of its values is null
     * @throws IllegalArgumentException if any expertise limit or the experience reward is negative
     */
    public SummonAlchemicalSlimeConfig {
        Validate.isTrue(expertiseSlimeLimit.values().stream().allMatch(limit -> limit >= 0),
                "expertise_slime_limit values must each be at least 0: %s", expertiseSlimeLimit);
        Validate.isTrue(experienceReward >= 0, "experience_reward must be at least 0: %s", experienceReward);
    }

    /**
     * How many alchemical slimes a villager of the expertise can own, which is 0 when the map has no entry for it.
     */
    public int ownershipLimitAt(@Nonnull Expertise expertise) {
        return this.expertiseSlimeLimit.getOrDefault(expertise.getConfigName(), 0);
    }

}
