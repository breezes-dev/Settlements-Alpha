package dev.breezes.settlements.application.hunger;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.floats.FloatConfig;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "hunger", type = ConfigurationType.BEHAVIOR)
public record HungerConfig(
        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "tick_interval_seconds",
                description = "How often hunger drains in seconds.",
                defaultValue = 30,
                min = 1,
                max = 3600)
        int tickIntervalSeconds,

        @FloatConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "drain_per_interval",
                description = "Baseline hunger drained each hunger interval.",
                defaultValue = 0.003f,
                min = 0.0f,
                max = 1.0f)
        float drainPerInterval,

        @FloatConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "sleeping_drain_multiplier",
                description = "Multiplier applied while the villager is sleeping.",
                defaultValue = 0.15f,
                min = 0.0f,
                max = 10.0f)
        float sleepingDrainMultiplier,

        @FloatConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "effect_start_threshold",
                description = "Hunger threshold where weakness and slowness begin to apply.",
                defaultValue = 0.3f,
                min = 0.0f,
                max = 1.0f)
        float effectStartThreshold,

        @FloatConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "eat_priority_threshold",
                description = "Hunger below which a meal consumes food and grants regeneration.",
                defaultValue = 0.7f,
                min = 0.0f,
                max = 1.0f)
        float eatPriorityThreshold
) {

}
