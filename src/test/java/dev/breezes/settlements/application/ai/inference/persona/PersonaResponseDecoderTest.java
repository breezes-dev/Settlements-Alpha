package dev.breezes.settlements.application.ai.inference.persona;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class PersonaResponseDecoderTest {

    private static final UUID VILLAGER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-000000000001");

    @Test
    void decodeLine_ignoresALineWhoseStringUsesAnEscapeJsonDoesNotDefine() {
        // Arrange: Gson's non-lenient reader would decode the apostrophe escape, and the persona would be kept for life
        String line = personaLine("Farmer\\'s sketch");

        // Act
        PersonaLineDecoding decoding = PersonaResponseDecoder.decodeLine(line, Set.of(VILLAGER_ID));

        // Assert
        assertInstanceOf(PersonaLineDecoding.Ignored.class, decoding);
    }

    @Test
    void decodeLine_acceptsTheSameLineWithoutTheUndefinedEscape() {
        // Arrange
        String line = personaLine("Farmer's sketch");

        // Act
        PersonaLineDecoding decoding = PersonaResponseDecoder.decodeLine(line, Set.of(VILLAGER_ID));

        // Assert
        assertInstanceOf(PersonaLineDecoding.Accepted.class, decoding);
    }

    @Test
    void decodeLine_rejectsAFailureBesideANullPersona() {
        // Arrange
        String line = "{\"villagerId\":\"" + VILLAGER_ID + "\",\"persona\":null,\"failure\":{\"reasonCode\":\"OUTPUT_INVALID\"}}";

        // Act
        PersonaLineDecoding decoding = PersonaResponseDecoder.decodeLine(line, Set.of(VILLAGER_ID));

        // Assert
        assertInstanceOf(PersonaLineDecoding.Rejected.class, decoding);
    }

    private static String personaLine(String characterSketch) {
        return "{\"villagerId\":\"" + VILLAGER_ID + "\",\"persona\":{\"characterSketch\":\"" + characterSketch
                + "\",\"phrasing\":\"They say what they saw.\",\"delivery\":\"They speak slowly.\"}}";
    }

}
