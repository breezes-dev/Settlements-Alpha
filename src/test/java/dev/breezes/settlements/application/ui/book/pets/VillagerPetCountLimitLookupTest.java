package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameCatConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameWolfConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric.SummonAlchemicalSlimeConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.mason.CarveTuffieConfig;
import dev.breezes.settlements.application.ai.catalog.BehaviorPoolResolver;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.PoolEntry;
import dev.breezes.settlements.domain.ai.catalog.ProfessionBehaviorPool;
import dev.breezes.settlements.domain.animal.PetCountLimit;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VillagerPetCountLimitLookupTest {

    private static final int KEPT = 1;
    private static final int WOLF_LIMIT = 5;
    private static final int CAT_LIMIT = 7;

    @Test
    void rowsFollowThePoolsOrder_andEachUsesItsOwnLimit() {
        // Arrange
        VillagerPetCountLimitLookup lookup = lookupFor(BehaviorKey.TAME_CAT, BehaviorKey.HARVEST_MELON,
                BehaviorKey.TAME_WOLF);

        // Act
        List<PetCountLimitRow> rows = lookup.rowsFor(VillagerProfessionKey.FARMER, Expertise.NOVICE, petType -> KEPT);

        // Assert
        assertEquals(List.of(BehaviorKey.TAME_CAT, BehaviorKey.TAME_WOLF),
                rows.stream().map(PetCountLimitRow::behavior).toList());
        assertEquals(List.of(new PetCountLimit(KEPT, CAT_LIMIT, null, 0), new PetCountLimit(KEPT, WOLF_LIMIT, null, 0)),
                rows.stream().map(PetCountLimitRow::countLimit).toList());
    }

    @Test
    void hasNoRows_whenTheTradeTakesInNoPets() {
        // Arrange
        VillagerPetCountLimitLookup lookup = lookupFor(BehaviorKey.HARVEST_MELON);

        // Act
        List<PetCountLimitRow> rows = lookup.rowsFor(VillagerProfessionKey.FARMER, Expertise.MASTER, petType -> KEPT);

        // Assert
        assertEquals(List.of(), rows);
    }

    @Test
    void hasNoRows_whenTheTradeHasNoPool() {
        // Arrange
        VillagerPetCountLimitLookup lookup = lookupFor(BehaviorKey.TAME_WOLF);

        // Act
        List<PetCountLimitRow> rows = lookup.rowsFor(VillagerProfessionKey.LIBRARIAN, Expertise.MASTER,
                petType -> KEPT);

        // Assert
        assertEquals(List.of(), rows);
    }

    private static VillagerPetCountLimitLookup lookupFor(BehaviorKey... farmerBehaviors) {
        FixedDurationBehaviorCatalog catalog = new FixedDurationBehaviorCatalog();
        ProfessionBehaviorPool.ProfessionBehaviorPoolBuilder pool = ProfessionBehaviorPool.builder()
                .profession(VillagerProfessionKey.FARMER);
        Stream.of(farmerBehaviors).forEach(key -> {
            catalog.describing(key, 1);
            pool.entry(PoolEntry.of(key));
        });

        return new VillagerPetCountLimitLookup(
                new BehaviorPoolResolver(catalog, Set.of(pool.build())),
                new TameWolfConfig(Map.of("novice", WOLF_LIMIT, "master", WOLF_LIMIT), 0),
                new TameCatConfig(Map.of("novice", CAT_LIMIT, "master", CAT_LIMIT), 0),
                new SummonAlchemicalSlimeConfig(Map.of(), 0),
                new CarveTuffieConfig(Map.of(), 1, 0));
    }

}
