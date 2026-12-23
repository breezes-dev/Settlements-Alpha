package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.animal.PetCountLimit;
import lombok.Builder;
import net.minecraft.world.entity.EntityType;

import java.util.function.Supplier;

/**
 * How many pets of one kind a villager keeps and may keep, and the behavior that gets it that kind.
 */
@Builder
public record PetCountLimitRow(BehaviorKey behavior,
                               Supplier<? extends EntityType<?>> petType,
                               PetCountLimit countLimit) {
}
