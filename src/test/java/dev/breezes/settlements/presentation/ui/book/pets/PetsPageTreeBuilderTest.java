package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetCountLimitEntry;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.domain.animal.PetCountLimit;
import dev.breezes.settlements.presentation.ui.pages.PageClick;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetsPageTreeBuilderTest {

    private static final ResourceLocation ANY_ID = ResourceLocation.withDefaultNamespace("anything");

    @Test
    void showsPictureAndNote_forAnAdultWithNeitherPetsNorRoom_orABaby() {
        VillagerPetsSnapshot nothing = snapshot(List.of(), List.of());

        assertTrue(PetsPageTreeBuilder.showsPictureAndNote(false, nothing));
        assertTrue(PetsPageTreeBuilder.showsPictureAndNote(true, null));
    }

    @Test
    void showsPictureAndNote_notForAnAdultWithAPet_withRoom_orWithUnknownFacts() {
        VillagerListedPet pet = VillagerListedPet.builder().petId(new UUID(0, 1)).petTypeId(ANY_ID).build();
        VillagerPetCountLimitEntry countLimit = VillagerPetCountLimitEntry.builder()
                .iconItemId(ANY_ID)
                .petTypeId(ANY_ID)
                .countLimit(PetCountLimit.builder().build())
                .build();

        assertFalse(PetsPageTreeBuilder.showsPictureAndNote(false, snapshot(List.of(pet), List.of())));
        assertFalse(PetsPageTreeBuilder.showsPictureAndNote(false, snapshot(List.of(), List.of(countLimit))));
        assertFalse(PetsPageTreeBuilder.showsPictureAndNote(false, null));
    }

    @Test
    void clickOnAFindablePet_looksForThatPet_andClosesTheBookOnlyWhenItIsFound() {
        // Arrange
        UUID presentPet = new UUID(0, 1);
        UUID departedPet = new UUID(0, 2);
        PetsPageTreeBuilder builder = new PetsPageTreeBuilder(false, new PetPortraits<>(pet -> null),
                presentPet::equals);

        // Act
        PageClick.Outcome present = builder.createFindClick(presentPet, true).perform();
        PageClick.Outcome departed = builder.createFindClick(departedPet, true).perform();

        // Assert
        assertEquals(PageClick.Outcome.CLOSE_BOOK, present);
        assertEquals(PageClick.Outcome.REFUSED, departed);
    }

    @Test
    void clickOnAPetTheRowCallsTooFar_isRefusedWithoutLookingForIt() {
        // Counterexample: a pet that arrived since the row was drawn would be found by a click the row says does nothing
        List<UUID> petsLookedFor = new ArrayList<>();
        PetsPageTreeBuilder builder = new PetsPageTreeBuilder(false, new PetPortraits<>(pet -> null),
                petsLookedFor::add);

        // Act
        PageClick.Outcome outcome = builder.createFindClick(new UUID(0, 1), false).perform();

        // Assert
        assertEquals(PageClick.Outcome.REFUSED, outcome);
        assertEquals(List.of(), petsLookedFor);
    }

    private static VillagerPetsSnapshot snapshot(List<VillagerListedPet> pets,
                                                 List<VillagerPetCountLimitEntry> countLimits) {
        return VillagerPetsSnapshot.builder().pets(pets).countLimits(countLimits).build();
    }

}
