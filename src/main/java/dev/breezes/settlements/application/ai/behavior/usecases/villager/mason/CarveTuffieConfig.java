package dev.breezes.settlements.application.ai.behavior.usecases.villager.mason;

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
 * Configuration for the mason's Tuffie carving.
 */
@BehaviorConfig(name = "carve_tuffie", type = ConfigurationType.BEHAVIOR)
public record CarveTuffieConfig(
        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_tuffie_limit",
                description = "Map of expertise to the maximum number of Tuffies a mason can own. Only a mason "
                        + "below its limit places a new carving or cuts a figure's face, which brings the Tuffie to "
                        + "life. An expertise missing from the map allows 0",
                deserializer = "StringToInteger",
                defaultValue = {
                        @MapEntry(key = "novice", value = "0"),
                        @MapEntry(key = "apprentice", value = "0"),
                        @MapEntry(key = "journeyman", value = "1"),
                        @MapEntry(key = "expert", value = "1"),
                        @MapEntry(key = "master", value = "2")
                })
        Map<String, Integer> expertiseTuffieLimit,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "stone_cost",
                description = "Stone a mason spends to place a carving, from the c:stones item tag",
                defaultValue = 8,
                min = 1)
        int stoneCost,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 2,
                min = 0)
        int experienceReward
) {

    /**
     * Creates a carving configuration with validated limits, cost, and experience reward.
     *
     * @throws NullPointerException     if the expertise limit map is null or validation encounters a null limit
     * @throws IllegalArgumentException if any expertise limit or the experience reward is negative, or the stone cost
     *                                  is below 1
     */
    public CarveTuffieConfig {
        Validate.isTrue(expertiseTuffieLimit.values().stream().allMatch(limit -> limit >= 0),
                "expertise_tuffie_limit values must each be at least 0: %s", expertiseTuffieLimit);
        Validate.isTrue(stoneCost >= 1, "stone_cost must be at least 1: %s", stoneCost);
        Validate.isTrue(experienceReward >= 0, "experience_reward must be at least 0: %s", experienceReward);
    }

    /**
     * How many Tuffies a villager of the expertise can own, which is 0 when the map has no entry for it.
     */
    public int ownershipLimitAt(@Nonnull Expertise expertise) {
        return this.expertiseTuffieLimit.getOrDefault(expertise.getConfigName(), 0);
    }

}
