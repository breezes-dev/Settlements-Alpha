package dev.breezes.settlements.domain.animal;

import dev.breezes.settlements.domain.animal.PetOwnershipTable.Bond;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetOwnershipTableTest {

    private static final UUID OWNER_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID OTHER_OWNER_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000002");
    private static final UUID FIRST_PET_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000001");
    private static final UUID SECOND_PET_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000002");
    private static final UUID THIRD_PET_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000003");
    private static final String SLIME_TYPE = "test:slime";
    private static final String WOLF_TYPE = "test:wolf";

    private PetOwnershipTable table;

    @BeforeEach
    void setUp() {
        this.table = new PetOwnershipTable();
    }

    @Test
    void bond_countsPetUnderItsOwnerAndType() {
        // Act
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.bond(SECOND_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.bond(THIRD_PET_ID, OWNER_ID, WOLF_TYPE);

        // Assert
        assertEquals(2, this.table.countOf(OWNER_ID, SLIME_TYPE));
        assertEquals(1, this.table.countOf(OWNER_ID, WOLF_TYPE));
        assertEquals(0, this.table.countOf(OTHER_OWNER_ID, SLIME_TYPE));
        assertTrue(this.table.isBonded(FIRST_PET_ID));
        assertTrue(this.table.isDirty());
    }

    @Test
    void bond_replacesPreviousOwner_whenPetIsBondedToAnotherOwner() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);

        // Act
        this.table.bond(FIRST_PET_ID, OTHER_OWNER_ID, SLIME_TYPE);

        // Assert
        assertEquals(List.of(), this.table.petIdsOf(OWNER_ID, SLIME_TYPE));
        assertEquals(List.of(FIRST_PET_ID), this.table.petIdsOf(OTHER_OWNER_ID, SLIME_TYPE));
        assertEquals(1, this.table.bondsView().size());
    }

    @Test
    void bond_staysClean_whenSameBondIsRepeated() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.clearDirty();

        // Act
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);

        // Assert
        assertFalse(this.table.isDirty());
        assertEquals(1, this.table.countOf(OWNER_ID, SLIME_TYPE));
    }

    @Test
    void release_dropsOnlyThatPet() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.bond(SECOND_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.clearDirty();

        // Act
        boolean released = this.table.release(FIRST_PET_ID);

        // Assert
        assertTrue(released);
        assertFalse(this.table.isBonded(FIRST_PET_ID));
        assertEquals(List.of(SECOND_PET_ID), this.table.petIdsOf(OWNER_ID, SLIME_TYPE));
        assertTrue(this.table.isDirty());
    }

    @Test
    void release_changesNothing_whenPetHasNoBond() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.clearDirty();

        // Act
        boolean released = this.table.release(SECOND_PET_ID);

        // Assert
        assertFalse(released);
        assertFalse(this.table.isDirty());
        assertEquals(1, this.table.countOf(OWNER_ID, SLIME_TYPE));
    }

    @Test
    void release_isIdempotent() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.release(FIRST_PET_ID);
        this.table.clearDirty();

        // Act
        boolean releasedAgain = this.table.release(FIRST_PET_ID);

        // Assert
        assertFalse(releasedAgain);
        assertFalse(this.table.isDirty());
    }

    @Test
    void releaseAllOf_dropsEveryBondOfThatOwnerOnly() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.bond(SECOND_PET_ID, OWNER_ID, WOLF_TYPE);
        this.table.bond(THIRD_PET_ID, OTHER_OWNER_ID, SLIME_TYPE);
        this.table.clearDirty();

        // Act
        boolean released = this.table.releaseAllOf(OWNER_ID);

        // Assert
        assertTrue(released);
        assertFalse(this.table.isBonded(FIRST_PET_ID));
        assertFalse(this.table.isBonded(SECOND_PET_ID));
        assertTrue(this.table.isBonded(THIRD_PET_ID));
        assertTrue(this.table.isDirty());
    }

    @Test
    void releaseAllOf_changesNothing_whenOwnerHasNoPets() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.clearDirty();

        // Act
        boolean released = this.table.releaseAllOf(OTHER_OWNER_ID);

        // Assert
        assertFalse(released);
        assertFalse(this.table.isDirty());
    }

    @Test
    void petIdsOf_filtersByTypeAndKeepsBondOrder() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.bond(SECOND_PET_ID, OWNER_ID, WOLF_TYPE);
        this.table.bond(THIRD_PET_ID, OWNER_ID, SLIME_TYPE);

        // Act and assert
        assertEquals(List.of(FIRST_PET_ID, THIRD_PET_ID), this.table.petIdsOf(OWNER_ID, SLIME_TYPE));
        assertEquals(List.of(SECOND_PET_ID), this.table.petIdsOf(OWNER_ID, WOLF_TYPE));
    }

    @Test
    void petIdsOf_listsOwnerPetsOfEveryTypeInBondOrder() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.bond(SECOND_PET_ID, OTHER_OWNER_ID, SLIME_TYPE);
        this.table.bond(THIRD_PET_ID, OWNER_ID, WOLF_TYPE);

        // Act
        List<UUID> petIds = this.table.petIdsOf(OWNER_ID);

        // Assert
        assertEquals(List.of(FIRST_PET_ID, THIRD_PET_ID), petIds);
    }

    @Test
    void bondsOf_listsOnlyTheOwnersBondsInBondOrderAndCountsThem() {
        // Arrange
        this.table.bond(SECOND_PET_ID, OWNER_ID, SLIME_TYPE);
        this.table.bond(THIRD_PET_ID, OTHER_OWNER_ID, SLIME_TYPE);
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);

        // Act
        List<UUID> petIds = this.table.bondsOf(OWNER_ID).map(Bond::petId).toList();

        // Assert
        assertEquals(List.of(SECOND_PET_ID, FIRST_PET_ID), petIds);
        assertEquals(2, this.table.countOf(OWNER_ID));
    }

    @Test
    void petIdsOf_isEmpty_whenOwnerHasNoPets() {
        // Arrange
        this.table.bond(FIRST_PET_ID, OWNER_ID, SLIME_TYPE);

        // Act
        List<UUID> petIds = this.table.petIdsOf(OTHER_OWNER_ID);

        // Assert
        assertEquals(List.of(), petIds);
    }

    @Test
    void construction_restoresBondsAndStartsClean() {
        // Arrange
        List<Bond> saved = List.of(
                Bond.builder().petId(FIRST_PET_ID).ownerId(OWNER_ID).petTypeId(SLIME_TYPE).build(),
                Bond.builder().petId(SECOND_PET_ID).ownerId(OWNER_ID).petTypeId(WOLF_TYPE).build());

        // Act
        PetOwnershipTable restored = new PetOwnershipTable(saved);

        // Assert
        assertEquals(1, restored.countOf(OWNER_ID, SLIME_TYPE));
        assertEquals(List.of(SECOND_PET_ID), restored.petIdsOf(OWNER_ID, WOLF_TYPE));
        assertFalse(restored.isDirty());
    }

}
