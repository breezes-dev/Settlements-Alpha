package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerFindablePetsTest {

    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);
    private static final UUID THIRD = new UUID(0, 3);
    private static final List<VillagerListedPet> LISTED = List.of(listed(FIRST), listed(SECOND), listed(THIRD));

    @Test
    void readFrom_keepsOnlyTheListedPetsThatCanBeFound() {
        // Act
        VillagerFindablePets findable = VillagerFindablePets.readFrom(List.of(listed(FIRST), listed(SECOND)),
                Set.of(SECOND, THIRD)::contains);

        // Assert
        assertEquals(Set.of(SECOND), findable.petIds());
    }

    @Test
    void matches_whileTheSamePetsCanBeFound() {
        // Arrange
        VillagerFindablePets findable = VillagerFindablePets.readFrom(LISTED, Set.of(FIRST, THIRD)::contains);

        // Act and assert
        assertTrue(findable.matches(LISTED, Set.of(THIRD, FIRST)::contains));
    }

    @Test
    void doesNotMatch_onceAPetArrives_leaves_orTradesPlacesWithAnother() {
        // Arrange
        VillagerFindablePets findable = VillagerFindablePets.readFrom(LISTED, Set.of(FIRST)::contains);

        // Act and assert
        assertFalse(findable.matches(LISTED, Set.of(FIRST, SECOND)::contains));
        assertFalse(findable.matches(LISTED, Set.of()::contains));
        assertFalse(findable.matches(LISTED, Set.of(SECOND)::contains));
    }

    @Test
    void doesNotMatch_onceAFindablePetIsNoLongerListed() {
        // Arrange
        VillagerFindablePets findable = VillagerFindablePets.readFrom(LISTED, Set.of(FIRST, SECOND)::contains);

        // Act and assert
        assertFalse(findable.matches(List.of(listed(FIRST)), Set.of(FIRST, SECOND)::contains));
    }

    private static VillagerListedPet listed(UUID petId) {
        return VillagerListedPet.builder()
                .petId(petId)
                .petTypeId(ResourceLocation.withDefaultNamespace("anything"))
                .build();
    }

}
