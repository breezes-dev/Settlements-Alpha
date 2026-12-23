package dev.breezes.settlements.application.economy.demand;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DemandSignalSetTest {

    private static final ItemMatch STONE = item("stone");
    private static final ItemMatch BEEF = item("beef");
    private static final ItemMatch PORK = item("pork");

    @Test
    void request_asksOnlyForWhatTheStockLacks_andClosesOnReachingItsTotal() {
        // Arrange
        DemandSignal request = request(STONE, List.of(), 8);
        DemandSignalSet requests = new DemandSignalSet(List.of(request));

        // Act
        int missingWithNone = request.missingCount(holding(Map.of()));
        int missingWithSome = request.missingCount(holding(Map.of(STONE, 5)));
        DemandSignalSet oneShort = requests.removeSatisfied(holding(Map.of(STONE, 7)));
        DemandSignalSet exactlyMet = requests.removeSatisfied(holding(Map.of(STONE, 8)));
        DemandSignalSet overstocked = requests.removeSatisfied(holding(Map.of(STONE, 20)));

        // Assert
        assertEquals(8, missingWithNone);
        assertEquals(3, missingWithSome);
        assertEquals(requests, oneShort);
        assertEquals(DemandSignalSet.empty(), exactlyMet);
        assertEquals(DemandSignalSet.empty(), overstocked);
    }

    @Test
    void anyOfRequests_allCloseTogether_onceOneAlternativeReachesTheTotalAlone() {
        // Arrange: either meat will do, so the villager asks for both
        DemandSignalSet requests = new DemandSignalSet(List.of(
                request(BEEF, List.of(PORK), 2),
                request(PORK, List.of(BEEF), 2)));

        // Act
        DemandSignalSet withPork = requests.removeSatisfied(holding(Map.of(PORK, 2)));
        DemandSignalSet withOneOfEach = requests.removeSatisfied(holding(Map.of(BEEF, 1, PORK, 1)));

        // Assert: one of each is not two of either
        assertEquals(DemandSignalSet.empty(), withPork);
        assertEquals(requests, withOneOfEach);
    }

    @Test
    void metRequest_leavesUnrelatedRequestsOpen() {
        // Arrange
        DemandSignal forStone = request(STONE, List.of(), 8);
        DemandSignal forBeef = request(BEEF, List.of(), 1);
        DemandSignalSet requests = new DemandSignalSet(List.of(forStone, forBeef));

        // Act
        DemandSignalSet open = requests.removeSatisfied(holding(Map.of(BEEF, 1)));

        // Assert
        assertEquals(new DemandSignalSet(List.of(forStone)), open);
    }

    @Test
    void savedRequest_keepsItsAlternatives() {
        // Arrange
        DemandSignal request = request(BEEF, List.of(PORK), 2);

        // Act
        JsonElement saved = DemandSignalCodec.DEMAND_SIGNAL_CODEC.encodeStart(JsonOps.INSTANCE, request).getOrThrow();
        DemandSignal loaded = DemandSignalCodec.DEMAND_SIGNAL_CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();

        // Assert
        assertEquals(request, loaded);
    }

    @Test
    void requestSavedWithoutAlternatives_stillLoads() {
        // Arrange: written out rather than encoded, since the encoder always writes alternatives
        JsonElement saved = JsonParser.parseString("""
                {
                  "match": {"item": "test:stone"},
                  "desiredCount": 8,
                  "priorityBoost": 0,
                  "source": "test",
                  "createdGameTime": 0,
                  "lastTouchedGameTime": 0
                }
                """);

        // Act
        DemandSignal loaded = DemandSignalCodec.DEMAND_SIGNAL_CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();

        // Assert
        assertEquals(request(STONE, List.of(), 8), loaded);
    }

    private static DemandSignal request(ItemMatch match, List<ItemMatch> alternatives, int desiredCount) {
        return DemandSignal.builder()
                .match(match)
                .alternatives(alternatives)
                .desiredCount(desiredCount)
                .priorityBoost(0)
                .source("test")
                .createdGameTime(0L)
                .lastTouchedGameTime(0L)
                .build();
    }

    private static ToIntFunction<ItemMatch> holding(Map<ItemMatch, Integer> counts) {
        return match -> counts.getOrDefault(match, 0);
    }

    private static ItemMatch item(String path) {
        return new ItemMatch.ItemRef(ResourceLocation.fromNamespaceAndPath("test", path));
    }

}
