package dev.breezes.settlements.application.ai.inference;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.MalformedJsonException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.IOException;
import java.io.StringReader;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Reading a response line as the inference contracts define it: strict JSON, null as omission, and unknown keys.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WireJson {

    private static final String ESCAPED_CHARACTERS = "\"\\/bfnrtu";
    private static final String NUMBER_CHARACTERS = "0123456789+-.eE";
    private static final Set<String> LITERALS = Set.of("true", "false", "null");

    /**
     * Parses the text as exactly one RFC 8259 JSON value in which no object repeats a key. Returns empty for anything
     * else, including the lenient syntax Gson's tree parser would accept.
     */
    public static Optional<JsonElement> parseStrict(@Nonnull String line) {
        if (!isRfc8259Lexically(line)) {
            return Optional.empty();
        }

        try {
            JsonReader reader = new JsonReader(new StringReader(line));
            readRequiringUniqueKeys(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                return Optional.empty();
            }
        } catch (IOException e) {
            return Optional.empty();
        }

        // Strict validation must precede tree parsing because the tree parser also accepts lenient JSON syntax.
        return Optional.of(JsonParser.parseString(line));
    }

    /**
     * Returns the member, or null when it is absent or JSON null. Use only where JSON null means omission.
     */
    @Nullable
    public static JsonElement presentMember(@Nonnull JsonObject object, @Nonnull String key) {
        JsonElement member = object.get(key);
        return member == null || member.isJsonNull() ? null : member;
    }

    public static boolean isString(@Nonnull JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    public static Optional<String> findUnknownKey(@Nonnull JsonObject object, @Nonnull Set<String> knownKeys) {
        for (String key : object.keySet()) {
            if (!knownKeys.contains(key)) {
                return Optional.of(key);
            }
        }

        return Optional.empty();
    }

    /**
     * Returns the RFC 6901 JSON Pointer of the member with the given key.
     */
    public static String childPointer(@Nonnull String parentPointer, @Nonnull String key) {
        // Escape tildes first so the tilde introduced by escaping a slash is not escaped again.
        return parentPointer + "/" + key.replace("~", "~0").replace("/", "~1");
    }

    /**
     * Whether every string and literal of the text is spelled as RFC 8259 allows. Gson 2.10.1's non-lenient reader still
     * accepts the escape backslash-apostrophe, a backslash before a raw line feed, raw control characters in strings, and
     * {@code true}, {@code false}, and {@code null} in any letter case, so the reader alone cannot enforce the contract.
     */
    private static boolean isRfc8259Lexically(String text) {
        boolean inString = false;
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (inString) {
                if (current < 0x20) {
                    return false;
                }
                if (current == '"') {
                    inString = false;
                } else if (current == '\\') {
                    index++;
                    if (index >= text.length() || ESCAPED_CHARACTERS.indexOf(text.charAt(index)) < 0) {
                        return false;
                    }
                    if (text.charAt(index) == 'u' && !isFourHexDigits(text, index + 1)) {
                        return false;
                    }
                }
            } else if (current == '"') {
                inString = true;
            } else if (current == '-' || (current >= '0' && current <= '9')) {
                // A number's exponent letter is not a literal
                while (index + 1 < text.length() && NUMBER_CHARACTERS.indexOf(text.charAt(index + 1)) >= 0) {
                    index++;
                }
            } else if (Character.isLetter(current)) {
                int end = index;
                while (end < text.length() && Character.isLetter(text.charAt(end))) {
                    end++;
                }
                if (!LITERALS.contains(text.substring(index, end))) {
                    return false;
                }
                index = end - 1;
            }
        }

        return true;
    }

    private static boolean isFourHexDigits(String text, int start) {
        if (start + 4 > text.length()) {
            return false;
        }
        for (int index = start; index < start + 4; index++) {
            if (Character.digit(text.charAt(index), 16) < 0 || text.charAt(index) > 'f') {
                return false;
            }
        }

        return true;
    }

    private static void readRequiringUniqueKeys(@Nonnull JsonReader reader) throws IOException {
        // Gson's tree retains only the last value for a repeated key, so detect duplicates before building the tree.
        switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                reader.beginObject();
                Set<String> names = new HashSet<>();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if (!names.add(name)) {
                        throw new MalformedJsonException("Repeated key " + name);
                    }
                    readRequiringUniqueKeys(reader);
                }
                reader.endObject();
            }
            case BEGIN_ARRAY -> {
                reader.beginArray();
                while (reader.hasNext()) {
                    readRequiringUniqueKeys(reader);
                }
                reader.endArray();
            }
            default -> reader.skipValue();
        }
    }

}
