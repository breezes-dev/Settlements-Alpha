package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.petting;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.integers.IntegerConfig;

@BehaviorConfig(name = "pet_animal", type = ConfigurationType.BEHAVIOR)
public record PetAnimalConfig(
        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "horizontal_scan_range",
                description = "Horizontal radius (in blocks) within which the villager will look for a pettable animal",
                defaultValue = 16,
                min = 5,
                max = 64)
        int horizontalScanRange,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "vertical_scan_range",
                description = "Vertical radius (in blocks) within which the villager will look for a pettable animal",
                defaultValue = 4,
                min = 1,
                max = 16)
        int verticalScanRange,

        @IntegerConfig(
                type = ConfigurationType.BEHAVIOR,
                identifier = "pet_count",
                description = "Number of times to pet the animal in one visit, spaced roughly a second apart",
                defaultValue = 3,
                min = 1,
                max = 10)
        int petCount
) {

}
