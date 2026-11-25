package dev.breezes.settlements.application.ai.situational;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CriticalHungerSituationalRuleTest {

    @Test
    void placesCriticalLineBetweenThresholds_whenEatingThresholdLeavesRoom() {
        float effectStartThreshold = 0.2f;
        float eatPriorityThreshold = 0.8f;

        float criticalLine = CriticalHungerSituationalRule.criticalHungerLine(effectStartThreshold, eatPriorityThreshold);

        assertTrue(criticalLine > effectStartThreshold);
        assertTrue(criticalLine < eatPriorityThreshold);
    }

    @Test
    void preservesTheOnlyAvailableMargin_whenThresholdsAreAdjacent() {
        float effectStartThreshold = 0.5f;
        float eatPriorityThreshold = Math.nextUp(effectStartThreshold);

        float criticalLine = CriticalHungerSituationalRule.criticalHungerLine(effectStartThreshold, eatPriorityThreshold);

        assertTrue(criticalLine > effectStartThreshold);
        assertTrue(criticalLine <= eatPriorityThreshold);
    }

    @Test
    void usesEatingThreshold_whenThresholdsCoincide() {
        float effectStartThreshold = 0.5f;
        float eatPriorityThreshold = effectStartThreshold;

        float criticalLine = CriticalHungerSituationalRule.criticalHungerLine(effectStartThreshold, eatPriorityThreshold);

        assertEquals(eatPriorityThreshold, criticalLine);
    }

    @Test
    void usesEatingThreshold_whenDebuffsStartBeforeEatingIsUseful() {
        float effectStartThreshold = 0.8f;
        float eatPriorityThreshold = 0.2f;

        float criticalLine = CriticalHungerSituationalRule.criticalHungerLine(effectStartThreshold, eatPriorityThreshold);

        assertEquals(eatPriorityThreshold, criticalLine);
    }

}
