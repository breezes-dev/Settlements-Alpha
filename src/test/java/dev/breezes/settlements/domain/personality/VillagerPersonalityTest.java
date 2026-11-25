package dev.breezes.settlements.domain.personality;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerPersonalityTest {

    private static final String SUPPLEMENTARY_CHARACTER = "💧";

    @Test
    void pending_holdsNoText() {
        // Arrange, Act
        VillagerPersonality personality = VillagerPersonality.pending();

        // Assert
        assertEquals(PersonalityStatus.PENDING, personality.status());
        assertEquals("", personality.characterSketch());
        assertEquals("", personality.phrasing());
        assertEquals("", personality.delivery());
    }

    @Test
    void constructor_rejectsAPendingPersonaThatHoldsText() {
        // Arrange
        VillagerPersonality.VillagerPersonalityBuilder builder = VillagerPersonality.builder()
                .status(PersonalityStatus.PENDING)
                .characterSketch("A gruff blacksmith.")
                .phrasing("")
                .delivery("");

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void constructor_rejectsAReadyPersonaWithAnEmptyText() {
        // Arrange
        VillagerPersonality.VillagerPersonalityBuilder withoutDelivery = readyBuilder().delivery("");
        VillagerPersonality.VillagerPersonalityBuilder withoutPhrasing = readyBuilder().phrasing("");
        VillagerPersonality.VillagerPersonalityBuilder withoutSketch = readyBuilder().characterSketch("");

        // Act, Assert
        assertThrows(IllegalArgumentException.class, withoutDelivery::build);
        assertThrows(IllegalArgumentException.class, withoutPhrasing::build);
        assertThrows(IllegalArgumentException.class, withoutSketch::build);
    }

    @Test
    void constructor_acceptsEachTextAtItsBoundAndRejectsOneCodePointOver() {
        // Arrange: supplementary characters make the bound count code points, not UTF-16 chars
        String sketchAtBound = SUPPLEMENTARY_CHARACTER.repeat(VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS);
        String phrasingAtBound = SUPPLEMENTARY_CHARACTER.repeat(VillagerPersonality.PHRASING_MAX_CODE_POINTS);
        String deliveryAtBound = SUPPLEMENTARY_CHARACTER.repeat(VillagerPersonality.DELIVERY_MAX_CODE_POINTS);

        // Act, Assert
        assertDoesNotThrow(() -> readyBuilder().characterSketch(sketchAtBound).phrasing(phrasingAtBound).delivery(deliveryAtBound).build());
        assertThrows(IllegalArgumentException.class, () -> readyBuilder().characterSketch(sketchAtBound + "x").build());
        assertThrows(IllegalArgumentException.class, () -> readyBuilder().phrasing(phrasingAtBound + "x").build());
        assertThrows(IllegalArgumentException.class, () -> readyBuilder().delivery(deliveryAtBound + "x").build());
    }

    @Test
    void constructor_rejectsAReadyPersonaWithATextThatIsNotNormalized() {
        // Arrange: each text fails on its own, and a blank text is non-empty yet normalizes to nothing
        VillagerPersonality.VillagerPersonalityBuilder blankSketch = readyBuilder().characterSketch(" ");
        VillagerPersonality.VillagerPersonalityBuilder paddedPhrasing = readyBuilder().phrasing(" Says little.");
        VillagerPersonality.VillagerPersonalityBuilder lineBreakInDelivery = readyBuilder().delivery("Slow,\nthen quick.");
        VillagerPersonality.VillagerPersonalityBuilder invisibleCharacter = readyBuilder().characterSketch("A gruff​ smith.");

        // Act, Assert
        assertThrows(IllegalArgumentException.class, blankSketch::build);
        assertThrows(IllegalArgumentException.class, paddedPhrasing::build);
        assertThrows(IllegalArgumentException.class, lineBreakInDelivery::build);
        assertThrows(IllegalArgumentException.class, invisibleCharacter::build);
    }

    @Test
    void isNormalizedText_acceptsSingleSpacesBetweenLettersAndRefusesEverythingElse() {
        // Act, Assert
        assertTrue(VillagerPersonality.isNormalizedText("A gruff blacksmith."));
        assertFalse(VillagerPersonality.isNormalizedText(""));
        assertFalse(VillagerPersonality.isNormalizedText("two  spaces"));
        assertFalse(VillagerPersonality.isNormalizedText("trailing "));
        assertFalse(VillagerPersonality.isNormalizedText("tab\tinside"));
    }

    private static VillagerPersonality.VillagerPersonalityBuilder readyBuilder() {
        return VillagerPersonality.builder()
                .status(PersonalityStatus.READY)
                .characterSketch("A gruff blacksmith.")
                .phrasing("Says little and means all of it.")
                .delivery("Slow, with a pause before the last word.");
    }

}
