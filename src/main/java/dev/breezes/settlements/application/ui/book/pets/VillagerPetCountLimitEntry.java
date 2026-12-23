package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.domain.animal.PetCountLimit;
import lombok.Builder;
import net.minecraft.resources.ResourceLocation;

/**
 * How many pets of one kind a villager keeps and may keep, as the book shows it.
 *
 * @param iconItemId the id of the item shown as the icon of the behavior that gets the villager this kind
 * @param petTypeId  the kind's entity type id
 * @param countLimit how many the villager keeps and may keep
 */
@Builder
public record VillagerPetCountLimitEntry(ResourceLocation iconItemId,
                                         ResourceLocation petTypeId,
                                         PetCountLimit countLimit) {
}
