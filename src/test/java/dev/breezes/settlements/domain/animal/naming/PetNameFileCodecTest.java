package dev.breezes.settlements.domain.animal.naming;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.breezes.settlements.domain.common.TranslatableName;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetNameFileCodecTest {

    @Test
    void readsPlainAndTranslatedNames() {
        // Act
        PetNameFile file = parse("""
                {
                  "pets": ["test:wolf", "test:cat"],
                  "names": ["Biscuit", {"translate": "test.name.turnip", "fallback": "Turnip"}],
                  "rare_names": ["Sir Biscuit"]
                }
                """).getOrThrow();

        // Assert
        assertEquals(List.of(ResourceLocation.parse("test:wolf"), ResourceLocation.parse("test:cat")),
                file.petTypeIds());
        assertEquals(PetNamePool.builder()
                .everydayNames(List.of(
                        TranslatableName.untranslated("Biscuit"),
                        TranslatableName.builder().text("Turnip").translationKey("test.name.turnip").build()))
                .rareNames(List.of(TranslatableName.untranslated("Sir Biscuit")))
                .build(), file.names());
    }

    @Test
    void readsAFileWithoutRareNames() {
        // Act
        PetNameFile file = parse("""
                {"pets": ["test:wolf"], "names": ["Biscuit"]}
                """).getOrThrow();

        // Assert
        assertTrue(file.names().rareNames().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"names\": [\"Biscuit\"]}",
            "{\"pets\": [], \"names\": [\"Biscuit\"]}",
            "{\"pets\": [\"Not An Id\"], \"names\": [\"Biscuit\"]}",
            "{\"pets\": [\"test:wolf\"]}",
            "{\"pets\": [\"test:wolf\"], \"names\": [\"\"]}",
            "{\"pets\": [\"test:wolf\"], \"names\": [\"  \"]}",
            "{\"pets\": [\"test:wolf\"], \"names\": [{\"translate\": \"test.name\"}]}",
            "{\"pets\": [\"test:wolf\"], \"names\": [{\"translate\": \"test.name\", \"fallback\": \" \"}]}",
            "{\"pets\": [\"test:wolf\"], \"names\": [{\"translate\": \"\", \"fallback\": \"Biscuit\"}]}",
            "{\"pets\": [\"test:wolf\"], \"names\": [\"Biscuit\"], \"rare_names\": \"Sir Biscuit\"}"
    })
    void refusesAMalformedFile(String document) {
        // Act
        DataResult<PetNameFile> parsed = parse(document);

        // Assert
        assertTrue(parsed.isError());
    }

    private static DataResult<PetNameFile> parse(String document) {
        return PetNameFileCodec.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(document));
    }

}
