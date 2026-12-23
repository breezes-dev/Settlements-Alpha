package dev.breezes.settlements.domain.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TranslatableNameTest {

    @Test
    void acceptsTextAndKeyAtTheLimit() {
        // Arrange
        String longest = "a".repeat(TranslatableName.MAX_LENGTH);

        // Act and Assert
        assertDoesNotThrow(() -> TranslatableName.builder().text(longest).translationKey(longest).build());
    }

    @Test
    void refusesTextOverTheLimit() {
        // Arrange
        String overlong = "a".repeat(TranslatableName.MAX_LENGTH + 1);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> TranslatableName.untranslated(overlong));
    }

    @Test
    void refusesAnEmptyOrOverlongTranslationKey() {
        // Arrange
        String overlong = "a".repeat(TranslatableName.MAX_LENGTH + 1);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> TranslatableName.builder()
                .text("Biscuit")
                .translationKey("")
                .build());
        assertThrows(IllegalArgumentException.class, () -> TranslatableName.builder()
                .text("Biscuit")
                .translationKey(overlong)
                .build());
    }

}
