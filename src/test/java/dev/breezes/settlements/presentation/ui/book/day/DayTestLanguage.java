package dev.breezes.settlements.presentation.ui.book.day;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Reads the translation keys a Day page's text uses and the mod's language files they must appear in.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DayTestLanguage {

    /**
     * The translation keys of a component and its siblings, in reading order, including nested argument components.
     */
    static List<String> translationKeysOf(Component component) {
        List<String> keys = new ArrayList<>();
        collectTranslationKeys(component, keys);
        return keys;
    }

    /**
     * The mod's language file for the language code, such as en_us.
     */
    static JsonObject languageFile(String languageCode) throws IOException {
        try (InputStream stream = DayTestLanguage.class.getResourceAsStream(
                "/assets/settlements/lang/" + languageCode + ".json")) {
            assertNotNull(stream, languageCode + ".json is on the classpath");
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }

    private static void collectTranslationKeys(Component component, List<String> keys) {
        if (component.getContents() instanceof TranslatableContents translatable) {
            keys.add(translatable.getKey());
            for (Object argument : translatable.getArgs()) {
                if (argument instanceof Component nested) {
                    collectTranslationKeys(nested, keys);
                }
            }
        }
        for (Component sibling : component.getSiblings()) {
            collectTranslationKeys(sibling, keys);
        }
    }

}
