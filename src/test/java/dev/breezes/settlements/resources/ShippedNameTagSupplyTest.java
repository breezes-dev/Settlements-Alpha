package dev.breezes.settlements.resources;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.breezes.settlements.domain.crafting.catalog.CraftIngredient;
import dev.breezes.settlements.domain.crafting.catalog.CraftRecipe;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.economy.catalog.OfferEntry;
import dev.breezes.settlements.domain.economy.catalog.SupplyEntry;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.infrastructure.minecraft.data.crafting.CraftCatalogDataManager;
import dev.breezes.settlements.infrastructure.minecraft.data.trading.SharedStockDataManager;
import dev.breezes.settlements.infrastructure.minecraft.data.trading.TradeCatalogDataManager;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that the shipped librarian catalogs let a librarian obtain the inputs of a name tag, craft it, and sell it.
 */
class ShippedNameTagSupplyTest {

    private static final ResourceLocation NAME_TAG_ID = ResourceLocation.withDefaultNamespace("name_tag");
    private static final ItemMatch NAME_TAG = new ItemMatch.ItemRef(NAME_TAG_ID);

    private final CraftCatalogDataManager craftCatalog = new CraftCatalogDataManager();
    private final TradeCatalogDataManager tradeCatalog = new TradeCatalogDataManager(new SharedStockDataManager());

    @BeforeEach
    void loadLibrarianCatalogs() {
        this.craftCatalog.reload(Map.of(ResourceLocation.parse("settlements:librarian"),
                readShippedJson("craft_catalog/librarian.json")));
        this.tradeCatalog.reload(Map.of(ResourceLocation.parse("settlements:librarian"),
                readShippedJson("trade_catalog/librarian.json")));
    }

    @Test
    void librariansBuyOrMakeEveryInputOfANameTag() {
        // Arrange
        CraftRecipe recipe = this.craftCatalog.recipesFor(VillagerProfessionKey.LIBRARIAN).stream()
                .filter(candidate -> candidate.output().itemId().equals(NAME_TAG_ID))
                .findFirst()
                .orElseThrow();

        // Act
        List<ItemMatch> missingInputs = recipe.inputs().stream()
                .map(CraftIngredient::match)
                .filter(input -> !this.isBoughtForCrafting(input) && !this.isMadeFromBoughtItems(input))
                .toList();

        // Assert
        assertTrue(missingInputs.isEmpty(), () -> "Neither bought nor made: " + missingInputs);
    }

    @Test
    void librariansCanSellANameTag_beforeTheirStockCapStopsTheirCrafting() {
        // Arrange: a recipe runs only while the villager holds less than its output's stock cap
        int stockCap = this.tradeCatalog.supplyFor(VillagerProfessionKey.LIBRARIAN).stream()
                .filter(supply -> supply.match().equals(NAME_TAG))
                .mapToInt(SupplyEntry::dumpAbove)
                .findFirst()
                .orElseThrow();

        // Act
        List<OfferEntry> offers = this.tradeCatalog.findOffers(VillagerProfessionKey.LIBRARIAN, NAME_TAG);

        // Assert
        assertFalse(offers.isEmpty());
        assertTrue(offers.getFirst().sellableCount(stockCap) > 0);
    }

    private boolean isBoughtForCrafting(ItemMatch item) {
        // An item the villager also sells is never bought past the stock it keeps for sale, so crafting can't spend it
        return this.tradeCatalog.findOffers(VillagerProfessionKey.LIBRARIAN, item).isEmpty()
                && this.tradeCatalog.demandsFor(VillagerProfessionKey.LIBRARIAN).stream()
                .anyMatch(demand -> demand.match().equals(item));
    }

    private boolean isMadeFromBoughtItems(ItemMatch item) {
        return this.craftCatalog.recipesFor(VillagerProfessionKey.LIBRARIAN).stream()
                .filter(recipe -> item.equals(new ItemMatch.ItemRef(recipe.output().itemId())))
                .anyMatch(recipe -> recipe.inputs().stream()
                        .allMatch(input -> this.isBoughtForCrafting(input.match())));
    }

    private static JsonElement readShippedJson(String path) {
        String resourcePath = "data/settlements/settlements/" + path;
        try (InputStream stream = ShippedNameTagSupplyTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(stream, resourcePath + " is not on the test classpath");
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read " + resourcePath, e);
        }
    }

}
