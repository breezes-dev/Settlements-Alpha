package dev.breezes.settlements.application.ai.behavior.usecases.villager;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameCatConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameWolfConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric.SummonAlchemicalSlimeConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.mason.CarveTuffieConfig;
import dev.breezes.settlements.domain.entities.Expertise;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PetOwnershipLimitConfigTest {

    private static final Map<String, Integer> MASTER_ONLY = Map.of("master", 6);

    @Test
    void answersTheMappedLimit() {
        // Act and Assert
        assertEquals(6, new TameWolfConfig(MASTER_ONLY, 0).ownershipLimitAt(Expertise.MASTER));
        assertEquals(6, new TameCatConfig(MASTER_ONLY, 0).ownershipLimitAt(Expertise.MASTER));
        assertEquals(6, new SummonAlchemicalSlimeConfig(MASTER_ONLY, 0).ownershipLimitAt(Expertise.MASTER));
        assertEquals(6, new CarveTuffieConfig(MASTER_ONLY, 1, 0).ownershipLimitAt(Expertise.MASTER));
    }

    @Test
    void allowsOneWolfOrCat_whenTheExpertiseHasNoEntry() {
        // Act and Assert
        assertEquals(1, new TameWolfConfig(MASTER_ONLY, 0).ownershipLimitAt(Expertise.NOVICE));
        assertEquals(1, new TameCatConfig(MASTER_ONLY, 0).ownershipLimitAt(Expertise.NOVICE));
    }

    @Test
    void allowsNoSlimeOrTuffie_whenTheExpertiseHasNoEntry() {
        // Act and Assert
        assertEquals(0, new SummonAlchemicalSlimeConfig(MASTER_ONLY, 0).ownershipLimitAt(Expertise.NOVICE));
        assertEquals(0, new CarveTuffieConfig(MASTER_ONLY, 1, 0).ownershipLimitAt(Expertise.NOVICE));
    }

}
