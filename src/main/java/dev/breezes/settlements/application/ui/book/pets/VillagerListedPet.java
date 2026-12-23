package dev.breezes.settlements.application.ui.book.pets;

import lombok.Builder;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * One pet in a villager's list.
 *
 * @param petId     the pet's entity UUID
 * @param petTypeId the pet's entity type id
 * @param state     what the pet is like, or null when that is unknown
 */
@Builder
public record VillagerListedPet(UUID petId,
                                ResourceLocation petTypeId,
                                @Nullable VillagerListedPetState state) {
}
