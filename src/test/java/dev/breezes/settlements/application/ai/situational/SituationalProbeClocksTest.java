package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SituationalProbeClocksTest {

    private static final ClockTicks INTERVAL = ClockTicks.of(40);
    private static final long SEED = 42L;

    private final SituationalProbeClocks clocks = new SituationalProbeClocks(new Random(SEED));
    private final BehaviorCadenceFacts facts = new BehaviorCadenceFacts(new Random(SEED));
    private final SituationalRule rule = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.MAY_INTERRUPT, INTERVAL);
    private final List<SituationalRule> rules = List.of(this.rule);

    @Test
    void isDue_afterOneIntervalOfTicks() {
        // Act
        this.advance(this.rules, INTERVAL.getTicks());

        // Assert
        assertTrue(this.clocks.isDue(this.rule));
    }

    @Test
    void isDue_staysDueWhileNothingEvaluatesTheTrigger() {
        // Arrange
        this.advance(this.rules, INTERVAL.getTicks());

        // Act
        this.advance(this.rules, 5 * INTERVAL.getTicks());

        // Assert
        assertTrue(this.clocks.isDue(this.rule));
    }

    @Test
    void tryStartProbe_makesTheClockWaitAFullIntervalAgain() {
        // Arrange
        this.advance(this.rules, INTERVAL.getTicks());

        // Act
        boolean started = this.clocks.tryStartProbe(this.rule, this.facts, INTERVAL.getTicks());

        // Assert
        assertTrue(started);
        assertFalse(this.clocks.isDue(this.rule));
        this.advance(this.rules, INTERVAL.getTicks() - 1);
        assertFalse(this.clocks.isDue(this.rule));
        this.advance(this.rules, 1);
        assertTrue(this.clocks.isDue(this.rule));
    }

    @Test
    void isDue_keepsEachRulesClockSeparate() {
        // Arrange
        ClockTicks slowInterval = ClockTicks.of(10 * INTERVAL.getTicks());
        SituationalRule slow = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.WHEN_FREE,
                slowInterval);
        List<SituationalRule> both = List.of(this.rule, slow);
        // Start both probes on the same tick so the test compares the full intervals after the first stagger.
        this.advance(both, slowInterval.getTicks());
        assertTrue(this.clocks.tryStartProbe(this.rule, this.facts, slowInterval.getTicks()));
        assertTrue(this.clocks.tryStartProbe(slow, this.facts, slowInterval.getTicks()));

        // Act
        this.advance(both, INTERVAL.getTicks());

        // Assert
        assertTrue(this.clocks.isDue(this.rule));
        assertFalse(this.clocks.isDue(slow));
    }

    private void advance(List<SituationalRule> rules, long ticks) {
        for (long tick = 0; tick < ticks; tick++) {
            this.clocks.advanceOneTick(rules);
        }
    }

}
