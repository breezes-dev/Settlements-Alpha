package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;

import javax.annotation.Nonnull;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Which of a villager's listed pets this client can point the reader to.
 *
 * @param petIds the entity UUIDs of those pets, unmodifiable
 */
@ClientSide
public record VillagerFindablePets(Set<UUID> petIds) {

    public VillagerFindablePets {
        petIds = Set.copyOf(petIds);
    }

    /**
     * Reads which of the listed pets can be found.
     *
     * @param canFindPet answers whether the pet with the entity UUID can be found now
     */
    public static VillagerFindablePets readFrom(@Nonnull List<VillagerListedPet> listedPets,
                                                @Nonnull Predicate<UUID> canFindPet) {
        Set<UUID> findablePetIds = new HashSet<>();
        for (VillagerListedPet pet : listedPets) {
            if (canFindPet.test(pet.petId())) {
                findablePetIds.add(pet.petId());
            }
        }
        return new VillagerFindablePets(findablePetIds);
    }

    /**
     * Whether a new reading of the listed pets, each listed once, would equal this one. It allocates nothing of its
     * own.
     *
     * @param canFindPet answers whether the pet with the entity UUID can be found now
     */
    public boolean matches(@Nonnull List<VillagerListedPet> listedPets, @Nonnull Predicate<UUID> canFindPet) {
        int findableCount = 0;
        // By index, since an iterator would allocate on every check
        for (int petIndex = 0; petIndex < listedPets.size(); petIndex++) {
            UUID petId = listedPets.get(petIndex).petId();
            if (canFindPet.test(petId)) {
                if (!this.petIds.contains(petId)) {
                    return false;
                }
                findableCount++;
            }
        }
        // A pet that can no longer be found, or is no longer listed, leaves the count short
        return findableCount == this.petIds.size();
    }

}
