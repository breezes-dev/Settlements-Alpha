package dev.breezes.settlements.infrastructure.minecraft.data.naming;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.breezes.settlements.domain.animal.naming.PetNamePool;
import dev.breezes.settlements.domain.common.TranslatableName;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PetNamePoolDataManagerTest {

    private static final ResourceLocation WOLF = ResourceLocation.parse("test:wolf");
    private static final ResourceLocation CAT = ResourceLocation.parse("test:cat");

    private final PetNamePoolDataManager manager = new PetNamePoolDataManager();

    @Test
    void addsEveryFilesNamesToEachKindItCovers_inFileIdOrder() {
        // Arrange: handed over out of id order, and across namespaces
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        files.put(ResourceLocation.parse("settlements:wolf"), json("""
                {"pets": ["test:wolf"], "names": ["Biscuit"], "rare_names": ["Sir Biscuit"]}
                """));
        files.put(ResourceLocation.parse("apack:shared"), json("""
                {"pets": ["test:wolf", "test:cat"], "names": ["Pepper"], "rare_names": ["Lord Pepper"]}
                """));

        // Act
        this.manager.reload(files);

        // Assert
        assertEquals(pool(List.of("Pepper", "Biscuit"), List.of("Lord Pepper", "Sir Biscuit")),
                this.manager.poolFor(WOLF));
        assertEquals(pool(List.of("Pepper"), List.of("Lord Pepper")), this.manager.poolFor(CAT));
    }

    @Test
    void countsANameOnce_whenTwoFilesAddIt() {
        // Arrange
        Map<ResourceLocation, JsonElement> files = Map.of(
                ResourceLocation.parse("apack:first"), json("""
                        {"pets": ["test:wolf"], "names": ["Biscuit", "Pepper"]}
                        """),
                ResourceLocation.parse("apack:second"), json("""
                        {"pets": ["test:wolf"], "names": ["Biscuit"]}
                        """));

        // Act
        this.manager.reload(files);

        // Assert
        assertEquals(pool(List.of("Biscuit", "Pepper"), List.of()), this.manager.poolFor(WOLF));
    }

    @Test
    void forgetsTheOldNames_whenReloaded() {
        // Arrange
        ResourceLocation fileId = ResourceLocation.parse("settlements:wolf");
        this.manager.reload(Map.of(fileId, json("""
                {"pets": ["test:wolf", "test:cat"], "names": ["Biscuit"]}
                """)));

        // Act
        this.manager.reload(Map.of(fileId, json("""
                {"pets": ["test:wolf"], "names": ["Pepper"]}
                """)));

        // Assert
        assertEquals(pool(List.of("Pepper"), List.of()), this.manager.poolFor(WOLF));
        assertEquals(PetNamePool.EMPTY, this.manager.poolFor(CAT));
    }

    @Test
    void everydayNamesOnlyOtherKindsHave_leavesOutRareNamesAndEveryNameTheKindHas() {
        // Arrange
        this.manager.reload(Map.of(
                ResourceLocation.parse("test:wolf"), json("""
                        {"pets": ["test:wolf"], "names": ["Biscuit"], "rare_names": ["Pepper"]}
                        """),
                ResourceLocation.parse("test:cat"), json("""
                        {
                          "pets": ["test:cat"],
                          "names": [{"translate": "test.name.biscuit", "fallback": "Biscuit"}, "Pepper", "Soot"],
                          "rare_names": ["Duchess Soot"]
                        }
                        """),
                ResourceLocation.parse("test:slime"), json("""
                        {"pets": ["test:slime"], "names": ["Soot", "Jello"]}
                        """)));

        // Act
        List<TranslatableName> names = this.manager.everydayNamesOnlyOtherKindsHave(WOLF);

        // Assert
        assertEquals(List.of("Jello", "Soot"), names.stream().map(TranslatableName::text).sorted().toList());
    }

    private static PetNamePool pool(List<String> everydayNames, List<String> rareNames) {
        return PetNamePool.builder()
                .everydayNames(everydayNames.stream().map(TranslatableName::untranslated).toList())
                .rareNames(rareNames.stream().map(TranslatableName::untranslated).toList())
                .build();
    }

    private static JsonElement json(String document) {
        return JsonParser.parseString(document);
    }

}
