package dev.breezes.settlements.application.ui.book;

import dev.breezes.settlements.application.hunger.HungerConfig;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class VillagerHungerCategoryTest {

    private static final float EFFECT_START = 0.25F;
    private static final float EAT_PRIORITY = 0.75F;
    private static final float STEP = 0.01F;

    private static final HungerConfig CONFIG = new HungerConfig(30, 0.003F, 0.15F, EFFECT_START, EAT_PRIORITY);

    @Test
    void categorize_aboveEatPriorityThreshold_isWellFed() {
        Assertions.assertEquals(VillagerHungerCategory.WELL_FED,
                VillagerHungerCategory.categorize(EAT_PRIORITY + STEP, CONFIG));
    }

    @Test
    void categorize_atEatPriorityThreshold_isHungry() {
        Assertions.assertEquals(VillagerHungerCategory.HUNGRY,
                VillagerHungerCategory.categorize(EAT_PRIORITY, CONFIG));
    }

    @Test
    void categorize_betweenThresholds_isHungry() {
        Assertions.assertEquals(VillagerHungerCategory.HUNGRY,
                VillagerHungerCategory.categorize((EFFECT_START + EAT_PRIORITY) / 2, CONFIG));
    }

    @Test
    void categorize_atEffectStartThreshold_isHungry() {
        Assertions.assertEquals(VillagerHungerCategory.HUNGRY,
                VillagerHungerCategory.categorize(EFFECT_START, CONFIG));
    }

    @Test
    void categorize_belowEffectStartThreshold_isStarving() {
        Assertions.assertEquals(VillagerHungerCategory.STARVING,
                VillagerHungerCategory.categorize(EFFECT_START - STEP, CONFIG));
    }

}
