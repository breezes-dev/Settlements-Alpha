package dev.breezes.settlements.application.ai.inference;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InferenceConfigTest {

    @Test
    void normalizedBaseUrl_stripsTrailingWhitespaceAndSlashes() {
        // Arrange
        InferenceConfig config = new InferenceConfig(
                true,
                "http://localhost:12345//   ",
                "",
                "en_us");

        // Act
        String normalizedBaseUrl = config.normalizedBaseUrl();

        // Assert
        assertEquals("http://localhost:12345", normalizedBaseUrl);
    }

    @Test
    void hasAcceptedLocaleShape_acceptsLowercaseLettersDigitsAndUnderscoresStartingWithALetter() {
        // Arrange, Act, Assert
        assertTrue(configWithLocale("en_us").hasAcceptedLocaleShape());
        assertTrue(configWithLocale("zh_cn").hasAcceptedLocaleShape());
        assertTrue(configWithLocale("x").hasAcceptedLocaleShape());
        assertTrue(configWithLocale("a_1_b2").hasAcceptedLocaleShape());
        assertTrue(configWithLocale("abcdefghijklmnop").hasAcceptedLocaleShape());
    }

    @Test
    void hasAcceptedLocaleShape_refusesWhatSisRefuses() {
        // Arrange, Act, Assert
        assertFalse(configWithLocale("").hasAcceptedLocaleShape());
        assertFalse(configWithLocale("en-US").hasAcceptedLocaleShape());
        assertFalse(configWithLocale("en_US").hasAcceptedLocaleShape());
        assertFalse(configWithLocale("1en").hasAcceptedLocaleShape());
        assertFalse(configWithLocale("_en").hasAcceptedLocaleShape());
        assertFalse(configWithLocale("en us").hasAcceptedLocaleShape());
        assertFalse(configWithLocale("en_us\n").hasAcceptedLocaleShape());
        assertFalse(configWithLocale("abcdefghijklmnopq").hasAcceptedLocaleShape());
    }

    private static InferenceConfig configWithLocale(String locale) {
        return new InferenceConfig(true, "http://localhost:12345", "", locale);
    }

}
