package dev.breezes.settlements.resources;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/**
 * Checks that tags in the shipped trade catalogs and shared stock have translations for their display names in every
 * shipped language file.
 */
class ShippedCatalogTagTranslationTest {

    private static final String LANG_RESOURCE_DIRECTORY = "assets/settlements/lang";
    private static final Set<String> REQUIRED_LANG_FILES = Set.of("en_us.json", "zh_cn.json");
    private static final Set<String> CATALOG_RESOURCE_DIRECTORIES = Set.of(
            "data/settlements/settlements/trade_catalog",
            "data/settlements/settlements/shared_stock");

    @Test
    void shippedCatalogs_referenceAtLeastOneTag() {
        // Arrange and Act
        Set<String> tags = collectReferencedTags();

        // Assert
        // An empty tag set would let every translation check pass without checking a tag
        assertFalse(tags.isEmpty(), "No tag found in the shipped catalogs; the discovery is likely broken");
    }

    @TestFactory
    Stream<DynamicTest> everyLangFile_translatesEveryTagTheShippedCatalogsReference() {
        // Arrange
        Set<String> referencedTags = collectReferencedTags();

        return discoverLangFiles().entrySet().stream()
                .map(langFile -> dynamicTest(langFile.getKey(), () -> {
                    // Arrange
                    Map<String, String> translations = readTranslations(langFile.getValue());

                    // Act
                    Set<String> untranslated = new TreeSet<>();
                    for (String tag : referencedTags) {
                        String translation = translations.get(translationKeyOf(tag));
                        if (translation == null || translation.isBlank()) {
                            untranslated.add(tag + " (needs " + translationKeyOf(tag) + ")");
                        }
                    }

                    // Assert
                    assertTrue(untranslated.isEmpty(),
                            () -> langFile.getKey() + " lacks a translation for: " + untranslated);
                }));
    }

    /**
     * Returns the item tag's translation key, joining the namespace and path with a dot and replacing path slashes
     * with dots.
     */
    private static String translationKeyOf(String tagId) {
        // Parsed as the game parses it, so an id without a namespace is the minecraft namespace's
        ResourceLocation id = ResourceLocation.parse(tagId);
        return "tag.item." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    private static Set<String> collectReferencedTags() {
        Set<String> tags = new TreeSet<>();
        for (String directory : CATALOG_RESOURCE_DIRECTORIES) {
            for (Path catalogFile : listJsonFiles(directory)) {
                try (JsonReader reader = new JsonReader(Files.newBufferedReader(catalogFile, StandardCharsets.UTF_8))) {
                    collectTagValues(JsonParser.parseReader(reader), tags);
                } catch (IOException e) {
                    throw new UncheckedIOException("Failed to read " + catalogFile, e);
                }
            }
        }
        return tags;
    }

    private static void collectTagValues(JsonElement element, Set<String> tags) {
        if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> member : element.getAsJsonObject().entrySet()) {
                if (member.getKey().equals("tag") && member.getValue().isJsonPrimitive()) {
                    tags.add(member.getValue().getAsString());
                } else {
                    collectTagValues(member.getValue(), tags);
                }
            }
        } else if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(child -> collectTagValues(child, tags));
        }
    }

    private static Map<String, String> readTranslations(Path langFile) {
        try (JsonReader reader = new JsonReader(Files.newBufferedReader(langFile, StandardCharsets.UTF_8))) {
            Map<String, String> translations = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                translations.put(entry.getKey(), entry.getValue().getAsString());
            }
            return translations;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read " + langFile, e);
        }
    }

    private static Map<String, Path> discoverLangFiles() {
        Map<String, Path> langFiles = new LinkedHashMap<>();
        for (Path file : listJsonFiles(LANG_RESOURCE_DIRECTORY)) {
            langFiles.put(file.getFileName().toString(), file);
        }
        for (String requiredLangFile : REQUIRED_LANG_FILES) {
            assertTrue(langFiles.containsKey(requiredLangFile), requiredLangFile + " was not discovered");
        }
        return langFiles;
    }

    private static Iterable<Path> listJsonFiles(String resourceDirectory) {
        // Classpath discovery covers the resources that ship after processing
        URL directory = ShippedCatalogTagTranslationTest.class.getClassLoader().getResource(resourceDirectory);
        assertNotNull(directory, resourceDirectory + " is not on the test classpath");
        // Recursive, as the game loads a data folder's nested files too
        try (Stream<Path> files = Files.walk(Path.of(directory.toURI()))) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("Failed to list " + resourceDirectory, e);
        }
    }

}
