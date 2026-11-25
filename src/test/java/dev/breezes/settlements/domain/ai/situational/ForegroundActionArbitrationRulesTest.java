package dev.breezes.settlements.domain.ai.situational;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the pure admission and ranking rules foreground arbitration applies.
 */
class ForegroundActionArbitrationRulesTest {

    @Test
    void isAdmittedDespiteProtectedPlan_blocksReactiveRequestsAgainstANonInterruptiblePlan() {
        assertFalse(ForegroundActionArbitrationRules.isAdmittedDespiteProtectedPlan(SituationalTier.REACTIVE, false));
    }

    @Test
    void isAdmittedDespiteProtectedPlan_blocksOpportunisticRequestsAgainstANonInterruptiblePlan() {
        assertFalse(ForegroundActionArbitrationRules.isAdmittedDespiteProtectedPlan(SituationalTier.OPPORTUNISTIC, false));
    }

    @Test
    void isAdmittedDespiteProtectedPlan_emergencyIgnoresPlanProtection() {
        assertTrue(ForegroundActionArbitrationRules.isAdmittedDespiteProtectedPlan(SituationalTier.EMERGENCY, false));
    }

    @Test
    void isAdmittedDespiteProtectedPlan_blocksDutyRequestsAgainstANonInterruptiblePlan() {
        assertFalse(ForegroundActionArbitrationRules.isAdmittedDespiteProtectedPlan(SituationalTier.DUTY, false));
    }

    @Test
    void isAdmittedDespiteProtectedPlan_admitsEveryTierAgainstAnInterruptiblePlan() {
        assertTrue(ForegroundActionArbitrationRules.isAdmittedDespiteProtectedPlan(SituationalTier.REACTIVE, true));
        assertTrue(ForegroundActionArbitrationRules.isAdmittedDespiteProtectedPlan(SituationalTier.OPPORTUNISTIC, true));
    }

    @Test
    void mayDisplacePlannedRun_whenFreeRuleNeverDisplacesEvenWhenTheWorkIsInterruptible() {
        for (SituationalTier tier : SituationalTier.values()) {
            assertFalse(ForegroundActionArbitrationRules.mayDisplacePlannedRun(tier, SituationalAdmissionMode.WHEN_FREE, true), tier.name());
        }
    }

    @Test
    void mayDisplacePlannedRun_protectedWorkAdmitsOnlyEmergency() {
        Set<SituationalTier> admitted = Arrays.stream(SituationalTier.values())
                .filter(tier -> ForegroundActionArbitrationRules.mayDisplacePlannedRun(tier, SituationalAdmissionMode.MAY_INTERRUPT, false))
                .collect(Collectors.toSet());

        assertEquals(Set.of(SituationalTier.EMERGENCY), admitted);
    }

    @Test
    void mayDisplacePlannedRun_interruptibleWorkAdmitsEveryTierThatMayInterrupt() {
        for (SituationalTier tier : SituationalTier.values()) {
            assertTrue(ForegroundActionArbitrationRules.mayDisplacePlannedRun(tier, SituationalAdmissionMode.MAY_INTERRUPT, true), tier.name());
        }
    }

    @Test
    void mayDisplaceSituationalRun_sameTierNeverDisplaces() {
        for (SituationalTier tier : SituationalTier.values()) {
            assertFalse(ForegroundActionArbitrationRules.mayDisplaceSituationalRun(tier, SituationalAdmissionMode.MAY_INTERRUPT, tier), tier.name());
        }
    }

    @Test
    void mayDisplaceSituationalRun_strictlyHigherTierDisplacesAndLowerDoesNot() {
        assertTrue(ForegroundActionArbitrationRules.mayDisplaceSituationalRun(
                SituationalTier.EMERGENCY, SituationalAdmissionMode.MAY_INTERRUPT, SituationalTier.OPPORTUNISTIC));
        assertFalse(ForegroundActionArbitrationRules.mayDisplaceSituationalRun(
                SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.MAY_INTERRUPT, SituationalTier.EMERGENCY));
    }

    @Test
    void mayDisplaceSituationalRun_whenFreeRuleNeverDisplacesEvenFromAHigherTier() {
        assertFalse(ForegroundActionArbitrationRules.mayDisplaceSituationalRun(
                SituationalTier.EMERGENCY, SituationalAdmissionMode.WHEN_FREE, SituationalTier.OPPORTUNISTIC));
    }

    @Test
    void isAdmittedDuringActivity_refusesTiersBelowDutyDuringAReactiveActivity() {
        assertFalse(ForegroundActionArbitrationRules.isAdmittedDuringActivity(SituationalTier.REACTIVE, true));
        assertFalse(ForegroundActionArbitrationRules.isAdmittedDuringActivity(SituationalTier.OPPORTUNISTIC, true));
    }

    @Test
    void isAdmittedDuringActivity_admitsDutyAndAboveDuringAReactiveActivity() {
        assertTrue(ForegroundActionArbitrationRules.isAdmittedDuringActivity(SituationalTier.DUTY, true));
        assertTrue(ForegroundActionArbitrationRules.isAdmittedDuringActivity(SituationalTier.EMERGENCY, true));
    }

    @Test
    void isAdmittedDuringActivity_admitsEveryTierDuringANonReactiveActivity() {
        for (SituationalTier tier : SituationalTier.values()) {
            assertTrue(ForegroundActionArbitrationRules.isAdmittedDuringActivity(tier, false), tier.name());
        }
    }

    @Test
    void isExemptFromBlockBoundaryCap_holdsForDutyAndEmergencyOnly() {
        // Arrange
        Set<SituationalTier> expectedExemptTiers = EnumSet.of(SituationalTier.EMERGENCY, SituationalTier.DUTY);

        // Act
        Set<SituationalTier> exemptTiers = Arrays.stream(SituationalTier.values())
                .filter(ForegroundActionArbitrationRules::isExemptFromBlockBoundaryCap)
                .collect(Collectors.toSet());

        // Assert
        assertEquals(expectedExemptTiers, exemptTiers);
    }

    @Test
    void isSubjectToFreeTimeGates_holdsOnlyForWhenFreeRulesBelowDuty() {
        // Arrange
        Set<SituationalTier> expectedGatedTiers = EnumSet.of(SituationalTier.REACTIVE, SituationalTier.OPPORTUNISTIC);

        // Act
        Set<SituationalTier> gatedTiers = Arrays.stream(SituationalTier.values())
                .filter(tier -> ForegroundActionArbitrationRules.isSubjectToFreeTimeGates(tier, SituationalAdmissionMode.WHEN_FREE))
                .collect(Collectors.toSet());

        // Assert
        assertEquals(expectedGatedTiers, gatedTiers);
    }

    @Test
    void isSubjectToFreeTimeGates_neverHoldsForRulesThatMayInterrupt() {
        for (SituationalTier tier : SituationalTier.values()) {
            assertFalse(ForegroundActionArbitrationRules.isSubjectToFreeTimeGates(tier, SituationalAdmissionMode.MAY_INTERRUPT), tier.name());
        }
    }

    @Test
    void firstOutOfTierOrder_returnsEmptyWhenTiersAreRankedHighestFirst() {
        List<SituationalTier> rankedTiers = List.of(
                SituationalTier.EMERGENCY, SituationalTier.REACTIVE, SituationalTier.REACTIVE, SituationalTier.OPPORTUNISTIC);

        assertTrue(ForegroundActionArbitrationRules.firstOutOfTierOrder(rankedTiers).isEmpty());
    }

    @Test
    void firstOutOfTierOrder_returnsTheIndexOfATierRankedBehindALowerOne() {
        List<SituationalTier> rankedTiers = List.of(SituationalTier.EMERGENCY, SituationalTier.OPPORTUNISTIC, SituationalTier.REACTIVE);

        OptionalInt outOfOrder = ForegroundActionArbitrationRules.firstOutOfTierOrder(rankedTiers);

        assertEquals(OptionalInt.of(2), outOfOrder);
    }

}
