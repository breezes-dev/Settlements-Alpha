package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;

class SituationalIntentionRulesTest {

    private static final BehaviorKey KEY = BehaviorKey.of("test_intention");

    private final FixedDurationBehaviorCatalog catalog = new FixedDurationBehaviorCatalog();

    @Test
    void duplicateBehaviorRulesAreRejectedEvenWhenTheirTiersDiffer() {
        // Arrange
        this.describe(InvocationUse.SITUATIONAL);
        IntentionSituationalRule first = new FakeIntentionSituationalRule(KEY, SituationalTier.DUTY, ClockTicks.ONE);
        IntentionSituationalRule second = new FakeIntentionSituationalRule(KEY, SituationalTier.OPPORTUNISTIC, ClockTicks.ONE);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> new SituationalIntentionRules(Set.of(first, second), this.catalog));
    }

    @Test
    void aRuleForAnAgendaOnlyDescriptorIsRejected() {
        // Arrange
        this.describe(InvocationUse.AGENDA);
        IntentionSituationalRule rule = new FakeIntentionSituationalRule(KEY, SituationalTier.OPPORTUNISTIC, ClockTicks.ONE);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> new SituationalIntentionRules(Set.of(rule), this.catalog));
    }

    @Test
    void aSituationalDescriptorWithoutARuleIsRejected() {
        // Arrange
        this.describe(InvocationUse.SITUATIONAL);

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> new SituationalIntentionRules(Set.of(), this.catalog));
    }

    private void describe(InvocationUse use) {
        this.catalog.describing(BehaviorPlanningMetadata.builder().key(KEY).planUse(use).build());
    }

}
