package dev.breezes.settlements.application.ai.behavior.usecases.villager.mason;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CarveTuffieConfigTest {

    private static final Map<String, Integer> ANY_TUFFIE_LIMITS = Map.of("journeyman", 1);
    private static final int ANY_STONE_COST = 8;
    private static final int ANY_EXPERIENCE_REWARD = 2;

    @Test
    void rejects_aFreeCarving() {
        // Arrange
        int freeStoneCost = 0;

        // Act, Assert
        // A free carving would require an invalid zero quantity of stone
        assertThrows(IllegalArgumentException.class,
                () -> new CarveTuffieConfig(ANY_TUFFIE_LIMITS, freeStoneCost, ANY_EXPERIENCE_REWARD));
    }

    @Test
    void accepts_aCarvingCostingOneStone() {
        // Arrange
        int oneStone = 1;

        // Act, Assert
        // A higher minimum would rule out packs that charge just one stone
        assertDoesNotThrow(() -> new CarveTuffieConfig(ANY_TUFFIE_LIMITS, oneStone, ANY_EXPERIENCE_REWARD));
    }

    @Test
    void rejects_aNegativeTuffieLimit() {
        // Arrange
        Map<String, Integer> tuffieLimits = Map.of("journeyman", 1, "novice", -1);

        // Act, Assert
        // Even a mason with no Tuffies cannot be below a negative limit
        assertThrows(IllegalArgumentException.class,
                () -> new CarveTuffieConfig(tuffieLimits, ANY_STONE_COST, ANY_EXPERIENCE_REWARD));
    }

    @Test
    void accepts_aTuffieLimitOfZero() {
        // Arrange
        Map<String, Integer> tuffieLimits = Map.of("novice", 0);

        // Act, Assert
        // A positive minimum would reject the default limit that prevents novices from starting carvings
        assertDoesNotThrow(() -> new CarveTuffieConfig(tuffieLimits, ANY_STONE_COST, ANY_EXPERIENCE_REWARD));
    }

    @Test
    void rejects_aNegativeExperienceReward() {
        // Arrange
        int negativeReward = -1;

        // Act, Assert
        // Zero disables the reward, so a negative value has no valid meaning
        assertThrows(IllegalArgumentException.class,
                () -> new CarveTuffieConfig(ANY_TUFFIE_LIMITS, ANY_STONE_COST, negativeReward));
    }

    @Test
    void accepts_disablingExperienceRewards() {
        // Arrange
        int disabledReward = 0;

        // Act, Assert
        // Operators need a way to disable the reward
        assertDoesNotThrow(() -> new CarveTuffieConfig(ANY_TUFFIE_LIMITS, ANY_STONE_COST, disabledReward));
    }

}
