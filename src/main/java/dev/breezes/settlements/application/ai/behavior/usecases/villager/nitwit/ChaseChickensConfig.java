package dev.breezes.settlements.application.ai.behavior.usecases.villager.nitwit;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.doubles.DoubleConfig;

@BehaviorConfig(name = "chase_chickens", type = ConfigurationType.BEHAVIOR)
public record ChaseChickensConfig(
        @DoubleConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "revenge_swarm_chance",
                description = "Chance (0-1) for a bullied chicken to summon a Cucco revenge swarm (Zelda easter egg)",
                defaultValue = 0.03,
                min = 0.0,
                max = 1.0)
        double revengeSwarmChance
) {

}
