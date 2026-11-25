package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "agenda", type = ConfigurationType.BEHAVIOR)
public record AgendaConfig(
        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "minimum_break_seconds",
                description = "Shortest pause in seconds after a villager's action ends or a planned start fails, before planned work selects its next action.",
                defaultValue = 10,
                min = 1,
                max = 120)
        int minimumBreakSeconds
) {

}
