package dev.breezes.settlements.domain.personality;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersonaLineageSnapshotTest {

    @Test
    void empty_hasNoCharacterSketch() {
        // Arrange, Act
        PersonaLineageSnapshot snapshot = PersonaLineageSnapshot.empty();

        // Assert
        assertFalse(snapshot.hasAnyCharacterSketch());
    }

    @Test
    void hasAnyCharacterSketch_trueWhenOnlyParentAHasOne() {
        // Arrange
        PersonaLineageSnapshot snapshot = new PersonaLineageSnapshot(new ParentPersona("A quiet farmer."), ParentPersona.unknown());

        // Act, Assert
        assertTrue(snapshot.hasAnyCharacterSketch());
    }

    @Test
    void hasAnyCharacterSketch_trueWhenOnlyParentBHasOne() {
        // Arrange
        PersonaLineageSnapshot snapshot = new PersonaLineageSnapshot(ParentPersona.unknown(), new ParentPersona("A loud cleric."));

        // Act, Assert
        assertTrue(snapshot.hasAnyCharacterSketch());
    }

}
