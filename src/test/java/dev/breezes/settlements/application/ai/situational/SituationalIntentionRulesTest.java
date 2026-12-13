package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.situational.ForegroundActionArbitrationRules;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void admittedDuringActivity_followsTheIntentionsOrder_whenRulesDiffer() {
        // Arrange
        BehaviorKey admitting = BehaviorKey.of("admitting_intention");
        BehaviorKey refusing = BehaviorKey.of("refusing_intention");
        FakeIntentionSituationalRule refusingRule = opportunisticRule(refusing).refusingEveryActivity();
        SituationalIntentionRules rules = this.rulesFor(opportunisticRule(admitting), refusingRule);
        List<BehaviorInvocation> forwards = List.of(invocation(admitting), invocation(refusing));
        List<BehaviorInvocation> backwards = List.of(invocation(refusing), invocation(admitting));

        // Act
        List<Boolean> admittedForwards = rules.admittedDuringActivity(forwards, null, false);
        List<Boolean> admittedBackwards = rules.admittedDuringActivity(backwards, null, false);

        // Assert
        assertEquals(List.of(true, false), admittedForwards);
        assertEquals(List.of(false, true), admittedBackwards);
    }

    @Test
    void admittedDuringActivity_admitsExactlyTheTiersAReactiveActivityAdmits() {
        // Arrange
        List<FakeIntentionSituationalRule> fakes = new ArrayList<>();
        List<BehaviorInvocation> intentions = new ArrayList<>();
        List<Boolean> expected = new ArrayList<>();
        for (SituationalTier tier : SituationalTier.values()) {
            BehaviorKey key = BehaviorKey.of("tier_" + tier.name().toLowerCase());
            fakes.add(new FakeIntentionSituationalRule(key, tier, ClockTicks.ONE));
            intentions.add(invocation(key));
            expected.add(ForegroundActionArbitrationRules.isAdmittedDuringActivity(tier, true));
        }
        SituationalIntentionRules rules = this.rulesFor(fakes.toArray(new FakeIntentionSituationalRule[0]));

        // Act
        List<Boolean> admitted = rules.admittedDuringActivity(intentions, null, true);

        // Assert
        assertEquals(expected, admitted);
    }

    @Test
    void admittedDuringActivity_givesEachIntentionOfTheSameBehaviorItsOwnFlag() {
        // Arrange
        SituationalIntentionRules rules = this.rulesFor(opportunisticRule(KEY));

        // Act
        List<Boolean> admitted = rules.admittedDuringActivity(List.of(invocation(KEY), invocation(KEY)), null, false);

        // Assert
        assertEquals(List.of(true, true), admitted);
    }

    @Test
    void admittedDuringActivity_doesNotAdmitAnIntentionWhoseBehaviorHasNoRule() {
        // Arrange
        SituationalIntentionRules rules = this.rulesFor(opportunisticRule(KEY));
        List<BehaviorInvocation> intentions = List.of(invocation(BehaviorKey.of("unregistered_intention")), invocation(KEY));

        // Act
        List<Boolean> admitted = rules.admittedDuringActivity(intentions, null, false);

        // Assert
        assertEquals(List.of(false, true), admitted);
    }

    @Test
    void admittedDuringActivity_isEmpty_forNoIntentions() {
        // Arrange
        SituationalIntentionRules rules = this.rulesFor(opportunisticRule(KEY));

        // Act
        List<Boolean> admitted = rules.admittedDuringActivity(List.of(), null, false);

        // Assert
        assertTrue(admitted.isEmpty());
    }

    @Test
    void admittedDuringActivity_returnsAnImmutableList() {
        // Arrange
        SituationalIntentionRules rules = this.rulesFor(opportunisticRule(KEY));
        List<Boolean> admitted = rules.admittedDuringActivity(List.of(invocation(KEY)), null, false);

        // Act and Assert
        assertThrows(UnsupportedOperationException.class, () -> admitted.add(true));
        assertThrows(UnsupportedOperationException.class, () -> admitted.set(0, false));
    }

    private SituationalIntentionRules rulesFor(FakeIntentionSituationalRule... rules) {
        for (FakeIntentionSituationalRule rule : rules) {
            this.catalog.describing(BehaviorPlanningMetadata.builder()
                    .key(rule.behaviorKey())
                    .planUse(InvocationUse.SITUATIONAL)
                    .build());
        }
        return new SituationalIntentionRules(Set.of(rules), this.catalog);
    }

    private static FakeIntentionSituationalRule opportunisticRule(BehaviorKey key) {
        return new FakeIntentionSituationalRule(key, SituationalTier.OPPORTUNISTIC, ClockTicks.ONE);
    }

    private static BehaviorInvocation invocation(BehaviorKey key) {
        return new BehaviorInvocation(key, "", InvocationArguments.NONE);
    }

    private void describe(InvocationUse use) {
        this.catalog.describing(BehaviorPlanningMetadata.builder().key(KEY).planUse(use).build());
    }

}
