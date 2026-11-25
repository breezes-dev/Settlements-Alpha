package dev.breezes.settlements.domain.personality;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParentPersonaTest {

    @Test
    void unknown_hasNoCharacterSketch() {
        // Arrange, Act
        ParentPersona persona = ParentPersona.unknown();

        // Assert
        assertFalse(persona.hasCharacterSketch());
    }

    @Test
    void hasCharacterSketch_trueForANonEmptySketch() {
        // Arrange, Act
        ParentPersona persona = new ParentPersona("A quiet farmer.");

        // Assert
        assertTrue(persona.hasCharacterSketch());
    }

    @Test
    void constructor_acceptsASketchAtTheBoundInCodePointsAndRejectsOneOver() {
        // Arrange: supplementary characters make the bound count code points, not UTF-16 chars
        String atBound = "💧".repeat(VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS);

        // Act, Assert
        assertDoesNotThrow(() -> new ParentPersona(atBound));
        assertThrows(IllegalArgumentException.class, () -> new ParentPersona(atBound + "x"));
    }

}
