package dev.breezes.settlements.application.ai.behavior.usecases.villager.courtship;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "courtship_initiate", type = ConfigurationType.BEHAVIOR)
public record CourtshipInitiateConfig(
        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "twins_chance_percent",
                description = "Percent chance (0-100) that a successful courtship produces twins.",
                defaultValue = 3,
                min = 0,
                max = 100)
        int twinsChancePercent,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "conception_chance_percent",
                description = "Percent chance (0-100) that a completed courtship produces a child. On failure "
                        + "the pair still had a successful date and both go on breed cooldown.",
                defaultValue = 70,
                min = 0,
                max = 100)
        int conceptionChancePercent,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "breed_cooldown_seconds",
                description = "Seconds both parents are placed on breed cooldown after courtship finishes",
                defaultValue = 2400,
                min = 300,
                max = 36000)
        int breedCooldownSeconds
) {

}
