package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.application.ui.book.pets.VillagerListedPetState;
import dev.breezes.settlements.domain.common.TranslatableName;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PetPortraitsTest {

    private static final UUID PET = new UUID(0, 1);
    private static final UUID OTHER_PET = new UUID(0, 2);
    private static final ResourceLocation WOLF = ResourceLocation.withDefaultNamespace("wolf");
    private static final ResourceLocation CAT = ResourceLocation.withDefaultNamespace("cat");

    private final PetPortraits<Object> portraits = new PetPortraits<>(pet -> new Object());

    @Test
    void sameKindAndLook_reuseThePortrait_whateverElseChanges() {
        // Arrange
        VillagerListedPet healthy = pet(PET, WOLF, state("brown").health(8).build());
        VillagerListedPet hurtAndNamed = pet(PET, WOLF, state("brown")
                .health(2)
                .customName(TranslatableName.untranslated("Biscuit"))
                .build());

        // Act
        Object first = this.portraits.portraitOf(healthy);
        Object afterChange = this.portraits.portraitOf(hurtAndNamed);

        // Assert
        assertSame(first, afterChange);
    }

    @Test
    void changedLook_remakesThePortrait_once() {
        // Arrange
        VillagerListedPet recolored = pet(PET, WOLF, state("black").build());
        Object before = this.portraits.portraitOf(pet(PET, WOLF, state("brown").build()));

        // Act
        Object after = this.portraits.portraitOf(recolored);

        // Assert
        assertNotSame(before, after);
        assertSame(after, this.portraits.portraitOf(recolored));
    }

    @Test
    void changedKind_remakesThePortrait() {
        // Arrange
        Object before = this.portraits.portraitOf(pet(PET, WOLF, state("brown").build()));

        // Act
        Object after = this.portraits.portraitOf(pet(PET, CAT, state("brown").build()));

        // Assert
        assertNotSame(before, after);
    }

    @Test
    void stateBecomingKnown_remakesThePortrait() {
        // Counterexample: a silhouette's stand-in has the look of any new pet, so the known pet would show a wrong coat
        Object silhouette = this.portraits.portraitOf(pet(PET, WOLF, null));

        // Act
        Object known = this.portraits.portraitOf(pet(PET, WOLF, state("brown").build()));

        // Assert
        assertNotSame(silhouette, known);
    }

    @Test
    void petLeavingTheList_losesOnlyItsOwnPortrait() {
        // Arrange
        VillagerListedPet staying = pet(PET, WOLF, state("brown").build());
        VillagerListedPet leaving = pet(OTHER_PET, WOLF, state("brown").build());
        Object stayingPortrait = this.portraits.portraitOf(staying);
        Object leavingPortrait = this.portraits.portraitOf(leaving);

        // Act
        this.portraits.keepOnly(List.of(staying));

        // Assert
        assertSame(stayingPortrait, this.portraits.portraitOf(staying));
        assertNotSame(leavingPortrait, this.portraits.portraitOf(leaving));
    }

    @Test
    void release_letsGoOfEveryPortrait() {
        // Arrange
        VillagerListedPet pet = pet(PET, WOLF, state("brown").build());
        Object before = this.portraits.portraitOf(pet);

        // Act
        this.portraits.release();

        // Assert
        assertNotSame(before, this.portraits.portraitOf(pet));
    }

    @Test
    void portraitThatCannotBeMade_isNotTriedAgain_evenWithANewDisplayTag() {
        // Arrange
        List<VillagerListedPet> petsTried = new ArrayList<>();
        PetPortraits<Object> failing = new PetPortraits<>(pet -> {
            petsTried.add(pet);
            throw new IllegalStateException("no portrait");
        });

        // Act
        Object first = failing.portraitOf(pet(PET, WOLF, state("brown").build()));
        Object second = failing.portraitOf(pet(PET, WOLF, state("black").build()));

        // Assert
        assertNull(first);
        assertNull(second);
        assertEquals(1, petsTried.size());
    }

    @Test
    void kindWithoutAPortrait_isAskedAboutOnce() {
        // Arrange
        List<VillagerListedPet> petsTried = new ArrayList<>();
        PetPortraits<Object> without = new PetPortraits<>(pet -> {
            petsTried.add(pet);
            return null;
        });
        VillagerListedPet pet = pet(PET, WOLF, state("brown").build());

        // Act
        Object first = without.portraitOf(pet);
        Object second = without.portraitOf(pet);

        // Assert
        assertNull(first);
        assertNull(second);
        assertEquals(1, petsTried.size());
    }

    @Test
    void portraitThatFailedWhileDrawn_staysGone_untilThePetLeavesTheList() {
        // Arrange
        VillagerListedPet pet = pet(PET, WOLF, state("brown").build());
        this.portraits.portraitOf(pet);

        // Act
        this.portraits.giveUpOn(pet, new IllegalStateException("cannot draw"));
        this.portraits.keepOnly(List.of(pet));
        Object whileListed = this.portraits.portraitOf(pet);
        this.portraits.keepOnly(List.of());
        Object afterReturning = this.portraits.portraitOf(pet);

        // Assert
        assertNull(whileListed);
        assertNotNull(afterReturning);
    }

    private static VillagerListedPet pet(UUID petId, ResourceLocation kind, VillagerListedPetState state) {
        return VillagerListedPet.builder().petId(petId).petTypeId(kind).state(state).build();
    }

    private static VillagerListedPetState.VillagerListedPetStateBuilder state(String coat) {
        // Built anew for each pet, as each packet brings its own tag
        CompoundTag displayTag = new CompoundTag();
        displayTag.putString("coat", coat);
        return VillagerListedPetState.builder().health(8).maxHealth(8).displayTag(displayTag);
    }

}
