package dev.breezes.settlements.application.ai.behavior.usecases.villager.fishing;

import dev.breezes.settlements.application.config.constants.BehaviorConfigConstants;
import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapConfig;
import dev.breezes.settlements.infrastructure.config.annotations.maps.MapEntry;

import java.util.Map;

@BehaviorConfig(name = "fishing", type = ConfigurationType.BEHAVIOR)
public record FishingConfig(

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "scan_range_horizontal",
                description = "Horizontal range (in blocks) to scan for nearby water.",
                defaultValue = 16,
                min = 5,
                max = 64)
        int scanRangeHorizontal,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "scan_range_vertical",
                description = "Vertical range (in blocks) to scan for nearby water.",
                defaultValue = 4,
                min = 1,
                max = 16)
        int scanRangeVertical,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "min_pond_depth",
                description = "Minimum depth (in blocks, including the candidate block itself) a water body must have to be considered fishable.",
                defaultValue = 1,
                min = 1,
                max = 8)
        int minPondDepth,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "min_pond_ring_water_count",
                description = "Minimum number (out of 8) of water source blocks at radius 2 around a candidate water block required to consider it part of a real pond or lake, rather than a narrow channel.",
                defaultValue = 4,
                min = 0,
                max = 8)
        int minPondRingWaterCount,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "min_wait_time_seconds",
                description = "Minimum time (in seconds) to wait for a fish to bite.",
                defaultValue = 5,
                min = 1,
                max = 60)
        int minWaitTimeSeconds,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "max_wait_time_seconds",
                description = "Maximum time (in seconds) to wait for a fish to bite. For reference, vanilla fishing takes around 5–30s.",
                defaultValue = 15,
                min = 10,
                max = 120)
        int maxWaitTimeSeconds,

        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_wait_time_scale",
                description = "Scale factor for fishing wait time per expertise level. Lower = faster fishing.",
                deserializer = "StringToDouble",
                defaultValue = {
                        @MapEntry(key = "novice", value = "1.0"),
                        @MapEntry(key = "apprentice", value = "0.95"),
                        @MapEntry(key = "journeyman", value = "0.9"),
                        @MapEntry(key = "expert", value = "0.8"),
                        @MapEntry(key = "master", value = "0.7")
                })
        Map<String, Double> expertiseWaitTimeScale,

        @MapConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "expertise_catch_rate",
                description = "Chance for a hooked bite to produce an actual catch per expertise level. Lower values mean more empty catches.",
                deserializer = "StringToDouble",
                defaultValue = {
                        @MapEntry(key = "novice", value = "0.40"),
                        @MapEntry(key = "apprentice", value = "0.50"),
                        @MapEntry(key = "journeyman", value = "0.75"),
                        @MapEntry(key = "expert", value = "0.90"),
                        @MapEntry(key = "master", value = "1.0")
                })
        Map<String, Double> expertiseCatchRate,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = BehaviorConfigConstants.EXPERIENCE_REWARD_IDENTIFIER,
                description = BehaviorConfigConstants.EXPERIENCE_REWARD_DESCRIPTION,
                defaultValue = 1,
                min = 0)
        int experienceReward

) {

    public FishingConfig {
        if (minWaitTimeSeconds > maxWaitTimeSeconds) {
            throw new IllegalArgumentException("minWaitTimeSeconds cannot be greater than maxWaitTimeSeconds");
        }
    }

}
