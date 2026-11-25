package dev.breezes.settlements.domain.ai.healing;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealingPotionTierTest {

    private static final int ALL_TIERS_ALLOWED = Integer.MAX_VALUE;
    private static final int NO_TIER_ALLOWED = Integer.MIN_VALUE;
    private static final Set<HealingPotionTier> ALL_SUPPLIED = Set.of(HealingPotionTier.values());

    @Test
    void choose_prefersRegeneration_whenTargetLacksItAndExpertiseAllowsIt() {
        HealingPotionTier chosen = HealingPotionTier.choose(ALL_TIERS_ALLOWED, false, ALL_SUPPLIED::contains);

        assertEquals(HealingPotionTier.REGENERATION, chosen);
    }

    @Test
    void choose_skipsRegeneration_whenTargetAlreadyRegenerates() {
        HealingPotionTier chosen = HealingPotionTier.choose(ALL_TIERS_ALLOWED, true, ALL_SUPPLIED::contains);

        assertEquals(HealingPotionTier.STRONG_HEALING, chosen);
    }

    @Test
    void choose_fallsBackToTheBestLowerHeldTier_whenTheBestIsNotSupplied() {
        Set<HealingPotionTier> held = Set.of(HealingPotionTier.HEALING);

        HealingPotionTier chosen = HealingPotionTier.choose(ALL_TIERS_ALLOWED, false, held::contains);

        assertEquals(HealingPotionTier.HEALING, chosen);
    }

    @Test
    void choose_returnsNull_whenNoAllowedTierIsSupplied() {
        Set<HealingPotionTier> held = Set.of(HealingPotionTier.REGENERATION);

        assertNull(HealingPotionTier.choose(ALL_TIERS_ALLOWED, true, held::contains));
        assertNull(HealingPotionTier.choose(ALL_TIERS_ALLOWED, false, tier -> false));
    }

    @Test
    void choose_returnsNull_whenExpertiseAllowsNoTier() {
        assertNull(HealingPotionTier.choose(NO_TIER_ALLOWED, false, ALL_SUPPLIED::contains));
    }

    @Test
    void choose_neverWorsensTheTier_asExpertiseGrows() {
        int previousOrdinal = Integer.MAX_VALUE;
        for (int expertiseLevel = 0; expertiseLevel <= 10; expertiseLevel++) {
            HealingPotionTier chosen = HealingPotionTier.choose(expertiseLevel, false, ALL_SUPPLIED::contains);
            int ordinal = chosen == null ? Integer.MAX_VALUE : chosen.ordinal();

            assertTrue(ordinal <= previousOrdinal, "expertise " + expertiseLevel + " chose a worse tier than a lower expertise");
            previousOrdinal = ordinal;
        }
    }

}
