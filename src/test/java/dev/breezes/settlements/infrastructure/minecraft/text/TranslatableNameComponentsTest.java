package dev.breezes.settlements.infrastructure.minecraft.text;

import dev.breezes.settlements.domain.common.TranslatableName;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TranslatableNameComponentsTest {

    private static final String KEY = "test.name.biscuit";

    @Test
    void nameOf_keepsTheKeyAndFallback_ofATranslationAlone() {
        // Arrange
        TranslatableName expected = TranslatableName.builder()
                .text("Biscuit")
                .translationKey(KEY)
                .build();

        // Act
        TranslatableName name = TranslatableNameComponents.nameOf(Component.translatableWithFallback(KEY, "Biscuit"));

        // Assert
        assertEquals(expected, name);
    }

    @Test
    void nameOf_cutsOverlongText_withoutSplittingACharacter() {
        // Arrange
        String filler = "a".repeat(TranslatableName.MAX_LENGTH - 1);

        // Act
        TranslatableName plain = TranslatableNameComponents.nameOf(Component.literal(filler + "bc"));
        TranslatableName endingInAPair = TranslatableNameComponents.nameOf(Component.literal(filler + "😀"));

        // Assert
        assertEquals(TranslatableName.untranslated(filler + "b"), plain);
        assertEquals(TranslatableName.untranslated(filler), endingInAPair);
    }

    @Test
    void componentOf_givesBackTheSameName() {
        // Arrange
        TranslatableName translated = TranslatableName.builder()
                .text("Biscuit")
                .translationKey(KEY)
                .build();
        TranslatableName untranslated = TranslatableName.untranslated("Biscuit");

        // Act and Assert
        assertEquals(translated, TranslatableNameComponents.nameOf(TranslatableNameComponents.componentOf(translated)));
        assertEquals(untranslated,
                TranslatableNameComponents.nameOf(TranslatableNameComponents.componentOf(untranslated)));
    }

}
