package dev.breezes.settlements.resources;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.breezes.settlements.domain.animal.naming.PetNameFile;
import dev.breezes.settlements.domain.animal.naming.PetNameFileCodec;
import dev.breezes.settlements.domain.common.TranslatableName;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the shipped pet name files against the kinds of pet they are for and the shipped language files.
 */
class ShippedPetNamesTest {

    private static final String LANG_DIRECTORY = "assets/settlements/lang";

    @ParameterizedTest
    @ValueSource(strings = {
            "settlements:settlements_wolf",
            "settlements:settlements_cat",
            "settlements:alchemical_slime",
            "settlements:tuffie"
    })
    void everyKindOfPet_hasEverydayAndRareNames(String petTypeId) {
        // Arrange
        ResourceLocation id = ResourceLocation.parse(petTypeId);

        // Act
        List<PetNameFile> files = shippedFiles().values().stream()
                .filter(file -> file.petTypeIds().contains(id))
                .toList();

        // Assert
        assertTrue(files.stream().anyMatch(file -> !file.names().everydayNames().isEmpty()));
        assertTrue(files.stream().anyMatch(file -> !file.names().rareNames().isEmpty()));
    }

    @Test
    void everyName_isTranslatedInEveryLangFile() {
        // Arrange
        List<TranslatableName> names = shippedNames();

        for (Path langFile : listJsonFiles(LANG_DIRECTORY)) {
            // Act
            Map<String, JsonElement> translations = readJson(langFile).getAsJsonObject().asMap();
            List<TranslatableName> untranslated = names.stream()
                    .filter(name -> name.translationKey() == null || !translations.containsKey(name.translationKey()))
                    .toList();

            // Assert
            assertTrue(untranslated.isEmpty(), () -> langFile.getFileName() + " does not translate " + untranslated);
        }
    }

    @Test
    void everyFallback_isTheEnglishTranslation() {
        // Arrange
        Map<String, JsonElement> english = listJsonFiles(LANG_DIRECTORY).stream()
                .filter(file -> file.endsWith("en_us.json"))
                .map(file -> readJson(file).getAsJsonObject().asMap())
                .findFirst()
                .orElseThrow();

        for (TranslatableName name : shippedNames()) {
            // Act
            String translation = english.get(name.translationKey()).getAsString();

            // Assert
            assertEquals(translation, name.text(), name.translationKey());
        }
    }

    private static List<TranslatableName> shippedNames() {
        List<TranslatableName> shippedNames = shippedFiles().values().stream()
                .map(PetNameFile::names)
                .flatMap(names -> Stream.concat(names.everydayNames().stream(), names.rareNames().stream()))
                .toList();
        assertFalse(shippedNames.isEmpty(), "No shipped pet names were discovered");
        return shippedNames;
    }

    private static Map<Path, PetNameFile> shippedFiles() {
        Map<Path, PetNameFile> files = new TreeMap<>();
        for (Path file : listJsonFiles("data/settlements/settlements/names/pets")) {
            files.put(file, PetNameFileCodec.CODEC.parse(JsonOps.INSTANCE, readJson(file))
                    .getOrThrow(message -> new AssertionError("Could not decode " + file + ": " + message)));
        }
        return files;
    }

    private static JsonElement readJson(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read " + file, e);
        }
    }

    private static List<Path> listJsonFiles(String resourceDirectory) {
        URL directory = ShippedPetNamesTest.class.getClassLoader().getResource(resourceDirectory);
        assertNotNull(directory, resourceDirectory + " is not on the test classpath");
        try (Stream<Path> files = Files.walk(Path.of(directory.toURI()))) {
            return files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("Failed to list " + resourceDirectory, e);
        }
    }

}
