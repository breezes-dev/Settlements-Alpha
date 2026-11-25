package dev.breezes.settlements.application.ai.inference;

import com.google.gson.JsonElement;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WireJsonTest {

    @Test
    void parseStrict_refusesTheApostropheEscape() {
        // Arrange: Gson's non-lenient reader accepts this escape, which RFC 8259 does not define
        String line = "{\"text\":\"Farmer\\'s sketch\"}";

        // Act, Assert
        assertTrue(WireJson.parseStrict(line).isEmpty());
    }

    @Test
    void parseStrict_refusesABackslashBeforeARawLineFeed() {
        // Arrange
        String line = "{\"text\":\"one\\\ntwo\"}";

        // Act, Assert
        assertTrue(WireJson.parseStrict(line).isEmpty());
    }

    @Test
    void parseStrict_refusesARawControlCharacterInAString() {
        // Arrange
        String lineWithTab = "{\"text\":\"one\ttwo\"}";
        String lineWithNul = "{\"text\":\"one\u0000two\"}";

        // Act, Assert
        assertTrue(WireJson.parseStrict(lineWithTab).isEmpty());
        assertTrue(WireJson.parseStrict(lineWithNul).isEmpty());
    }

    @Test
    void parseStrict_refusesLiteralsNotInLowercase() {
        // Act, Assert
        assertTrue(WireJson.parseStrict("{\"value\":NULL}").isEmpty());
        assertTrue(WireJson.parseStrict("{\"value\":True}").isEmpty());
        assertTrue(WireJson.parseStrict("{\"value\":[FALSE]}").isEmpty());
    }

    @Test
    void parseStrict_refusesAnEscapeThatIsNotDefined() {
        // Act, Assert
        assertTrue(WireJson.parseStrict("{\"text\":\"a\\qb\"}").isEmpty());
        assertTrue(WireJson.parseStrict("{\"text\":\"a\\u12g4b\"}").isEmpty());
        assertTrue(WireJson.parseStrict("{\"text\":\"a\\u12\"}").isEmpty());
    }

    @Test
    void parseStrict_readsWellFormedLinesIncludingEscapesLiteralsAndNumbers() {
        // Arrange
        String line = "{\"text\":\"quote \\\" slash \\\\ solidus \\/ \\b\\f\\n\\r\\t \\u00e9 \\u00E9\","
                + "\"flag\":true,\"off\":false,\"none\":null,\"count\":-12.5e+3,\"list\":[1E2,0]}";

        // Act
        Optional<JsonElement> parsed = WireJson.parseStrict(line);

        // Assert
        assertTrue(parsed.isPresent());
        assertEquals("quote \" slash \\ solidus / \b\f\n\r\t \u00e9 \u00e9",
                parsed.get().getAsJsonObject().get("text").getAsString());
        assertTrue(parsed.get().getAsJsonObject().get("flag").getAsBoolean());
        assertTrue(parsed.get().getAsJsonObject().get("none").isJsonNull());
    }

    @Test
    void parseStrict_stillRefusesARepeatedKey() {
        // Act, Assert
        assertTrue(WireJson.parseStrict("{\"a\":1,\"a\":2}").isEmpty());
    }

}
