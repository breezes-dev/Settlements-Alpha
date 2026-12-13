package dev.breezes.settlements.domain.ai.catalog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BehaviorKeyTest {

    @Test
    void displayNameKey_usesBehaviorTranslationPrefixAndId() {
        // Arrange
        BehaviorKey behaviorKey = BehaviorKey.HARVEST_ORE;

        // Act
        String displayNameKey = behaviorKey.displayNameKey();

        // Assert
        assertEquals("ui.settlements.behavior.behavior.harvest_ore", displayNameKey);
    }

    @Test
    void acceptsAnId_atTheMaximumLength() {
        // Arrange
        String id = "a".repeat(BehaviorKey.MAX_ID_LENGTH);

        // Act, Assert
        assertTrue(BehaviorKey.isValidId(id));
        assertEquals(id, new BehaviorKey(id).id());
    }

    @Test
    void rejectsAnId_oneCharacterPastTheMaximumLength() {
        // Arrange
        String id = "a".repeat(BehaviorKey.MAX_ID_LENGTH + 1);

        // Act, Assert
        assertFalse(BehaviorKey.isValidId(id));
        assertThrows(IllegalArgumentException.class, () -> new BehaviorKey(id));
    }

    @Test
    void rejectsAnId_whenBlank() {
        // Arrange
        String id = "  ";

        // Act, Assert
        assertFalse(BehaviorKey.isValidId(id));
        assertThrows(IllegalArgumentException.class, () -> new BehaviorKey(id));
    }

}
