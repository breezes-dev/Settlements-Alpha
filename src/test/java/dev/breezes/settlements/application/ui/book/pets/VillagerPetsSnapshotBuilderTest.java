package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.domain.animal.PetOwnershipTable.Bond;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VillagerPetsSnapshotBuilderTest {

    private static final String KNOWN_TYPE = "test:wolf";
    private static final String UNKNOWN_TYPE = "test:gone";

    @Test
    void petsPastTheLimit_areCountedAndNeverDescribed() {
        // Arrange
        List<Bond> bonds = IntStream.range(0, VillagerPetsLimits.MAX_PETS + 3)
                .mapToObj(index -> bond(index, KNOWN_TYPE))
                .toList();
        int[] describedCount = {0};

        // Act
        VillagerPetsSnapshot snapshot = list(bonds, bond -> {
            describedCount[0]++;
            return describe(bond);
        });

        // Assert
        assertEquals(bonds.stream().limit(VillagerPetsLimits.MAX_PETS).map(Bond::petId).toList(),
                snapshot.pets().stream().map(VillagerListedPet::petId).toList());
        assertEquals(3, snapshot.petsLeftOut());
        assertEquals(VillagerPetsLimits.MAX_PETS, describedCount[0]);
    }

    @Test
    void bondThatCannotBeListed_isSkippedAndNotCountedAsLeftOut() {
        // Arrange
        List<Bond> bonds = List.of(bond(1, KNOWN_TYPE), bond(2, UNKNOWN_TYPE), bond(3, KNOWN_TYPE));

        // Act
        VillagerPetsSnapshot snapshot = list(bonds, VillagerPetsSnapshotBuilderTest::describe);

        // Assert
        assertEquals(List.of(bonds.get(0).petId(), bonds.get(2).petId()),
                snapshot.pets().stream().map(VillagerListedPet::petId).toList());
        assertEquals(0, snapshot.petsLeftOut());
    }

    private static VillagerPetsSnapshot list(List<Bond> bonds, Function<Bond, VillagerListedPet> describe) {
        return VillagerPetsSnapshotBuilder.buildWithinPetLimit(bonds.iterator(), bonds.size(), describe, List.of());
    }

    private static VillagerListedPet describe(Bond bond) {
        if (bond.petTypeId().equals(UNKNOWN_TYPE)) {
            return null;
        }
        return VillagerListedPet.builder()
                .petId(bond.petId())
                .petTypeId(ResourceLocation.parse(bond.petTypeId()))
                .state(null)
                .build();
    }

    private static Bond bond(int petNumber, String petTypeId) {
        return Bond.builder()
                .petId(new UUID(0L, petNumber))
                .ownerId(new UUID(1L, 0L))
                .petTypeId(petTypeId)
                .build();
    }

}
