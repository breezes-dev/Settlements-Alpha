package dev.breezes.settlements.domain.ai.situational;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SituationalTierTest {

    @Test
    void outranksReactive_whenEmergency() {
        SituationalTier candidate = SituationalTier.EMERGENCY;
        SituationalTier current = SituationalTier.REACTIVE;

        boolean outranks = candidate.isAbove(current);

        assertTrue(outranks);
    }

    @Test
    void outranksDuty_whenEmergency() {
        // Counterexample: DUTY declared above EMERGENCY, so combat never preempts a running raid duty.
        SituationalTier candidate = SituationalTier.EMERGENCY;
        SituationalTier current = SituationalTier.DUTY;

        boolean outranks = candidate.isAbove(current);

        assertTrue(outranks);
    }

    @Test
    void outranksReactive_whenDuty() {
        // Counterexample: DUTY declared below REACTIVE, so the reactive-activity rule admits a trade invite mid-raid.
        SituationalTier candidate = SituationalTier.DUTY;
        SituationalTier current = SituationalTier.REACTIVE;

        boolean outranks = candidate.isAbove(current);

        assertTrue(outranks);
    }

    @Test
    void outranksOpportunistic_whenReactive() {
        SituationalTier candidate = SituationalTier.REACTIVE;
        SituationalTier current = SituationalTier.OPPORTUNISTIC;

        boolean outranks = candidate.isAbove(current);

        assertTrue(outranks);
    }

    @Test
    void doesNotOutrank_whenTiersAreEqual() {
        SituationalTier candidate = SituationalTier.REACTIVE;
        SituationalTier current = SituationalTier.REACTIVE;

        boolean outranks = candidate.isAbove(current);

        assertFalse(outranks);
    }

    @Test
    void doesNotOutrankReactive_whenOpportunistic() {
        SituationalTier candidate = SituationalTier.OPPORTUNISTIC;
        SituationalTier current = SituationalTier.REACTIVE;

        boolean outranks = candidate.isAbove(current);

        assertFalse(outranks);
    }

}
