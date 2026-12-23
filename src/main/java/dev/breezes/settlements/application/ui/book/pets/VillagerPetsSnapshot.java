package dev.breezes.settlements.application.ui.book.pets;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

import java.util.List;

/**
 * A display snapshot of a villager's pets and of how many it may keep. Both lists are unmodifiable and compared in
 * order.
 *
 * @param pets        the pets in the order they were bonded, each listed once, with no null elements
 * @param petsLeftOut the nonnegative number of pets beyond the list limit
 * @param countLimits the count and limit of each kind of pet the villager takes in, with no null elements
 */
@Builder
public record VillagerPetsSnapshot(List<VillagerListedPet> pets,
                                   int petsLeftOut,
                                   List<VillagerPetCountLimitEntry> countLimits) {

    /**
     * @throws IllegalArgumentException if petsLeftOut is negative or a pet is listed twice
     * @throws NullPointerException     if either list or any of its elements is null
     */
    public VillagerPetsSnapshot {
        Validate.isTrue(petsLeftOut >= 0, "petsLeftOut must be at least 0: %s", petsLeftOut);
        pets = List.copyOf(pets);
        countLimits = List.copyOf(countLimits);
        Validate.isTrue(pets.stream().map(VillagerListedPet::petId).distinct().count() == pets.size(),
                "pets must not list a pet twice");
    }

}
