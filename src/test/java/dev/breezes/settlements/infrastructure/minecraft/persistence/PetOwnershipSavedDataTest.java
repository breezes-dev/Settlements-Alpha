package dev.breezes.settlements.infrastructure.minecraft.persistence;

import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetOwnershipSavedDataTest {

    private static final UUID OWNER_ID = new UUID(0L, 1L);
    private static final UUID OTHER_OWNER_ID = new UUID(0L, 2L);
    private static final UUID FIRST_PET_ID = new UUID(0L, 11L);
    private static final UUID SECOND_PET_ID = new UUID(0L, 12L);
    private static final String PET_TYPE = "test:wolf";

    /**
     * The record reads no registry, so a provider holding none stands in for the level's.
     */
    private static final HolderLookup.Provider REGISTRIES = HolderLookup.Provider.create(Stream.empty());

    @Test
    void savedState_survivesASaveAndLoad() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, state("Biscuit"));

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertEquals(state("Biscuit"), loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void unnamedPetState_survivesASaveAndLoad() {
        // Arrange
        PetState unnamed = stateBuilder().customName(null).build();
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, unnamed);

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertEquals(unnamed, loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void translatedPetName_survivesASaveAndLoad() {
        // Arrange
        PetState translated = stateBuilder().customName(translatedName()).build();
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, translated);

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertEquals(translated, loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void load_keepsTheNameAsWritten_whenItWasSavedWithoutATranslationKey() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, stateBuilder().customName(translatedName()).build());
        CompoundTag file = record.save(new CompoundTag(), REGISTRIES);
        stateTagOf(file).remove("name_translation_key");

        // Act
        PetOwnershipSavedData loaded = PetOwnershipSavedData.load(file, REGISTRIES);

        // Assert
        assertEquals(state("Biscuit"), loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void bondWithoutAState_survivesASaveAndLoad() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertEquals(List.of(FIRST_PET_ID), loaded.petIdsOf(OWNER_ID));
        assertNull(loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void petOrder_survivesASaveAndLoad_andARebondedPetComesLast() {
        // Arrange: enough pets that an unordered map would almost never give this order back
        List<UUID> petIds = IntStream.range(0, 20).mapToObj(index -> new UUID(index * 7_919L, index)).toList();
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        petIds.forEach(petId -> record.bond(petId, OWNER_ID, PET_TYPE));
        record.bond(petIds.getFirst(), OTHER_OWNER_ID, PET_TYPE);
        record.bond(petIds.getFirst(), OWNER_ID, PET_TYPE);
        List<UUID> expected = new ArrayList<>(petIds.subList(1, petIds.size()));
        expected.add(petIds.getFirst());

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertEquals(expected, record.petIdsOf(OWNER_ID));
        assertEquals(expected, loaded.petIdsOf(OWNER_ID));
    }

    @Test
    void load_readsABondFileWithoutStates() {
        // Arrange
        CompoundTag entry = new CompoundTag();
        entry.putUUID("pet", FIRST_PET_ID);
        entry.putUUID("owner", OWNER_ID);
        entry.putString("type", PET_TYPE);
        ListTag bonds = new ListTag();
        bonds.add(entry);
        CompoundTag file = new CompoundTag();
        file.put("bonds", bonds);

        // Act
        PetOwnershipSavedData loaded = PetOwnershipSavedData.load(file, REGISTRIES);

        // Assert
        assertEquals(List.of(FIRST_PET_ID), loaded.petIdsOf(OWNER_ID));
        assertNull(loaded.savedStateOf(FIRST_PET_ID));
    }

    @ParameterizedTest
    @ValueSource(strings = {"health", "max_health", "dimension", "position"})
    void load_keepsTheBondAndDropsTheState_whenAFieldIsMissing(String missingField) {
        // Arrange
        CompoundTag file = fileWithOneState();
        stateTagOf(file).remove(missingField);

        // Act
        PetOwnershipSavedData loaded = PetOwnershipSavedData.load(file, REGISTRIES);

        // Assert
        assertTrue(loaded.isBonded(FIRST_PET_ID));
        assertNull(loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void load_keepsTheBondAndDropsTheState_whenTheNameIsTooLong() {
        // Arrange
        CompoundTag file = fileWithOneState();
        stateTagOf(file).putString("name", "a".repeat(TranslatableName.MAX_LENGTH + 1));

        // Act
        PetOwnershipSavedData loaded = PetOwnershipSavedData.load(file, REGISTRIES);

        // Assert
        assertTrue(loaded.isBonded(FIRST_PET_ID));
        assertNull(loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void load_keepsTheBondAndDropsTheState_whenTheStateIsNotACompound() {
        // Arrange
        CompoundTag file = fileWithOneState();
        file.getList("bonds", Tag.TAG_COMPOUND).getCompound(0).putString("state", "garbage");

        // Act
        PetOwnershipSavedData loaded = PetOwnershipSavedData.load(file, REGISTRIES);

        // Assert
        assertTrue(loaded.isBonded(FIRST_PET_ID));
        assertNull(loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void release_dropsTheStateWithTheBond() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, state("Biscuit"));

        // Act
        record.release(FIRST_PET_ID);

        // Assert
        assertNull(record.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void releaseAllOf_dropsOnlyTheOwnersStates() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.bond(SECOND_PET_ID, OTHER_OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, state("Biscuit"));
        record.saveState(SECOND_PET_ID, state("Pepper"));

        // Act
        record.releaseAllOf(OWNER_ID);

        // Assert
        assertNull(record.savedStateOf(FIRST_PET_ID));
        assertEquals(state("Pepper"), record.savedStateOf(SECOND_PET_ID));
    }

    @Test
    void bond_dropsTheState_whenThePetIsBondedToAnotherOwner() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, state("Biscuit"));

        // Act
        record.bond(FIRST_PET_ID, OTHER_OWNER_ID, PET_TYPE);

        // Assert
        assertNull(record.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void bond_keepsTheState_whenTheBondIsUnchanged() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, state("Biscuit"));

        // Act
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);

        // Assert
        assertEquals(state("Biscuit"), record.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void saveState_ignoresAPetWithoutABond() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();

        // Act
        record.saveState(FIRST_PET_ID, state("Biscuit"));

        // Assert
        assertNull(record.savedStateOf(FIRST_PET_ID));
        assertFalse(record.isDirty());
    }

    @Test
    void saveState_marksTheRecordForSaving_onlyWhenTheStateChanges() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.setDirty(false);

        // Act
        record.saveState(FIRST_PET_ID, state("Biscuit"));
        boolean dirtyAfterNewState = record.isDirty();
        record.setDirty(false);
        record.saveState(FIRST_PET_ID, state("Biscuit"));

        // Assert
        assertTrue(dirtyAfterNewState);
        assertFalse(record.isDirty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void namingDecision_survivesASaveAndLoad(boolean ownerWantsToName) {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveNamingDecision(FIRST_PET_ID, ownerWantsToName);

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertEquals(ownerWantsToName, loaded.namingDecisionOf(FIRST_PET_ID));
    }

    @Test
    void load_leavesTheOwnerUndecided_whenTheFileHoldsNoNamingDecision() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertNull(loaded.namingDecisionOf(FIRST_PET_ID));
    }

    @Test
    void release_dropsTheNamingDecisionWithTheBond() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveNamingDecision(FIRST_PET_ID, false);

        // Act
        record.release(FIRST_PET_ID);

        // Assert
        assertNull(record.namingDecisionOf(FIRST_PET_ID));
    }

    @Test
    void releaseAllOf_dropsOnlyTheOwnersNamingDecisions() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.bond(SECOND_PET_ID, OTHER_OWNER_ID, PET_TYPE);
        record.saveNamingDecision(FIRST_PET_ID, true);
        record.saveNamingDecision(SECOND_PET_ID, true);

        // Act
        record.releaseAllOf(OWNER_ID);

        // Assert
        assertNull(record.namingDecisionOf(FIRST_PET_ID));
        assertEquals(true, record.namingDecisionOf(SECOND_PET_ID));
    }

    @Test
    void bond_dropsTheNamingDecision_onlyWhenTheOwnerChanges() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveNamingDecision(FIRST_PET_ID, false);

        // Act
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        Boolean decisionUnderTheSameOwner = record.namingDecisionOf(FIRST_PET_ID);
        record.bond(FIRST_PET_ID, OTHER_OWNER_ID, PET_TYPE);

        // Assert
        assertEquals(false, decisionUnderTheSameOwner);
        assertNull(record.namingDecisionOf(FIRST_PET_ID));
    }

    @Test
    void saveNamingDecision_ignoresAPetWithoutABond() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();

        // Act
        record.saveNamingDecision(FIRST_PET_ID, true);

        // Assert
        assertNull(record.namingDecisionOf(FIRST_PET_ID));
        assertFalse(record.isDirty());
    }

    @Test
    void saveNamingDecision_marksTheRecordForSaving_onlyWhenTheDecisionChanges() {
        // Arrange
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.setDirty(false);

        // Act
        record.saveNamingDecision(FIRST_PET_ID, false);
        boolean dirtyAfterNewDecision = record.isDirty();
        record.setDirty(false);
        record.saveNamingDecision(FIRST_PET_ID, false);

        // Assert
        assertTrue(dirtyAfterNewDecision);
        assertFalse(record.isDirty());
    }

    @Test
    void petState_refusesADisplayTagOverTheLimit() {
        // Arrange
        CompoundTag oversizedDisplayTag = displayTagWithCoatOfLength(PetState.MAX_DISPLAY_TAG_BYTES);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> stateBuilder().displayTag(oversizedDisplayTag).build());
    }

    @Test
    void stateWithoutALook_survivesASaveAndLoad() {
        // Arrange
        PetState withoutDisplayTag = stateBuilder().displayTag(null).build();
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, withoutDisplayTag);

        // Act
        PetOwnershipSavedData loaded = reload(record);

        // Assert
        assertEquals(withoutDisplayTag, loaded.savedStateOf(FIRST_PET_ID));
    }

    @Test
    void load_dropsOnlyTheLook_whenItIsMissingMalformedOrOversized() {
        // Arrange
        CompoundTag missing = fileWithOneState();
        stateTagOf(missing).remove("display");
        CompoundTag malformed = fileWithOneState();
        stateTagOf(malformed).putString("display", "spotted");
        CompoundTag oversized = fileWithOneState();
        stateTagOf(oversized).put("display", displayTagWithCoatOfLength(PetState.MAX_DISPLAY_TAG_BYTES));

        for (CompoundTag file : List.of(missing, malformed, oversized)) {
            // Act
            PetOwnershipSavedData loaded = PetOwnershipSavedData.load(file, REGISTRIES);

            // Assert: a pet that loses its whole state to a bad display tag turns into a nameless silhouette
            assertEquals(stateBuilder().customName(TranslatableName.untranslated("Biscuit")).displayTag(null).build(),
                    loaded.savedStateOf(FIRST_PET_ID));
        }
    }

    private static CompoundTag displayTagWithCoatOfLength(int length) {
        CompoundTag displayTag = new CompoundTag();
        displayTag.putString("coat", "c".repeat(length));
        return displayTag;
    }

    private static PetState state(String customName) {
        return stateBuilder().customName(TranslatableName.untranslated(customName)).build();
    }

    private static TranslatableName translatedName() {
        return TranslatableName.builder()
                .text("Biscuit")
                .translationKey("test.name.biscuit")
                .build();
    }

    private static PetState.PetStateBuilder stateBuilder() {
        return PetState.builder()
                .health(7.5F)
                .maxHealth(40.0F)
                .dimension(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("test:elsewhere")))
                .position(new BlockPos(-12, 70, 345))
                .displayTag(displayTagWithCoatOfLength(1));
    }

    private static CompoundTag fileWithOneState() {
        PetOwnershipSavedData record = new PetOwnershipSavedData();
        record.bond(FIRST_PET_ID, OWNER_ID, PET_TYPE);
        record.saveState(FIRST_PET_ID, state("Biscuit"));
        return record.save(new CompoundTag(), REGISTRIES);
    }

    private static CompoundTag stateTagOf(CompoundTag file) {
        return file.getList("bonds", Tag.TAG_COMPOUND).getCompound(0).getCompound("state");
    }

    private static PetOwnershipSavedData reload(PetOwnershipSavedData record) {
        return PetOwnershipSavedData.load(record.save(new CompoundTag(), REGISTRIES), REGISTRIES);
    }

}
