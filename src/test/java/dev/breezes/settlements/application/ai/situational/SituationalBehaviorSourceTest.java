package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.agenda.AgendaTestBundles;
import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFactsTestSupport;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.application.ai.execution.InstalledRunFixtures;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SituationalBehaviorSourceTest {

    private static final BehaviorKey KEY = BehaviorKey.of("test_behavior");
    private static final ClockTicks PROBE_INTERVAL = ClockTicks.of(40);
    private static final ClockTicks THROTTLE = ClockTicks.of(500);
    private static final long SEED = 5L;
    private static final long FAILURE_TIME = 20_000L;

    private final SituationalProbeClocks clocks = new SituationalProbeClocks(new Random(SEED));
    private final BehaviorCadenceFacts facts = new BehaviorCadenceFacts(new Random(SEED));
    private final FixedDurationBehaviorCatalog catalog = new FixedDurationBehaviorCatalog();
    private final AgendaExecutionState agenda = new AgendaExecutionState(new Random(SEED));

    @Test
    void constructor_rejectsARuleRankedBehindALowerTier() {
        // Arrange
        CodeOwnedSituationalRule opportunistic = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC);
        CodeOwnedSituationalRule reactive = new FakeSituationalRule(SituationalTier.REACTIVE);

        // Act and Assert
        assertThrows(IllegalArgumentException.class,
                () -> new SituationalBehaviorSource(List.of(opportunistic, reactive),
                        new SituationalIntentionRules(Set.of(), this.catalog), this.catalog));
    }

    @Test
    void constructor_acceptsRulesSharingATier() {
        // Arrange
        CodeOwnedSituationalRule first = new FakeSituationalRule(SituationalTier.REACTIVE);
        CodeOwnedSituationalRule second = new FakeSituationalRule(SituationalTier.REACTIVE);

        // Act and Assert
        assertDoesNotThrow(() -> new SituationalBehaviorSource(List.of(first, second),
                new SituationalIntentionRules(Set.of(), this.catalog), this.catalog));
    }

    @Test
    void tryStartProbe_whenTheClockIsDueAndNothingWaits_restartsTheClock() {
        // Arrange
        SituationalRule rule = this.ruleWithAttemptThrottle();
        this.makeProbeDue(rule);

        // Act
        boolean started = this.clocks.tryStartProbe(rule, this.facts, FAILURE_TIME);

        // Assert
        assertTrue(started);
        assertFalse(this.clocks.isDue(rule));
    }

    @Test
    void tryStartProbe_whenTheClockIsNotDue_doesNotStart() {
        // Arrange
        SituationalRule rule = this.ruleWithAttemptThrottle();
        this.clocks.advanceOneTick(List.of(rule));

        // Act
        boolean started = this.clocks.tryStartProbe(rule, this.facts, FAILURE_TIME);

        // Assert
        assertFalse(started);
    }

    @Test
    void tryStartProbe_whenAWaitIsInEffect_keepsTheDueClockUnspent() {
        // Arrange
        SituationalRule rule = this.ruleWithAttemptThrottle();
        this.makeProbeDue(rule);
        BehaviorCadenceFactsTestSupport.record(this.facts, KEY, CadenceFactKind.ATTEMPT_FAILED, FAILURE_TIME);

        // Act
        boolean started = this.clocks.tryStartProbe(rule, this.facts, FAILURE_TIME + THROTTLE.getTicks() - 1);

        // Assert
        assertFalse(started);
        assertTrue(this.clocks.isDue(rule));
    }

    @Test
    void tryStartProbe_onTheFirstTickTheWaitHasEnded_startsWithoutWaitingForAnotherInterval() {
        // Arrange
        SituationalRule rule = this.ruleWithAttemptThrottle();
        this.makeProbeDue(rule);
        BehaviorCadenceFactsTestSupport.record(this.facts, KEY, CadenceFactKind.ATTEMPT_FAILED, FAILURE_TIME);
        long waitEnd = FAILURE_TIME + THROTTLE.getTicks();
        this.clocks.tryStartProbe(rule, this.facts, waitEnd - 1);
        // Intervals pass while the wait is in effect
        for (int tick = 0; tick < 3 * PROBE_INTERVAL.getTicks(); tick++) {
            this.clocks.advanceOneTick(List.of(rule));
        }

        // Act
        boolean started = this.clocks.tryStartProbe(rule, this.facts, waitEnd);

        // Assert
        assertTrue(started);
    }

    @Test
    void tryStartProbe_whenTheRuleDeclaresNoWait_ignoresRecordedFacts() {
        // Arrange
        SituationalRule rule = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);
        this.makeProbeDue(rule);
        BehaviorCadenceFactsTestSupport.record(this.facts, KEY, CadenceFactKind.ATTEMPT_FAILED, FAILURE_TIME);

        // Act
        boolean started = this.clocks.tryStartProbe(rule, this.facts, FAILURE_TIME);

        // Assert
        assertTrue(started);
    }

    @Test
    void isAdmissibleDuring_refusesATierBelowDutyDuringAReactiveActivity() {
        // Arrange
        SituationalRule invite = new FakeSituationalRule(SituationalTier.REACTIVE);

        // Act
        boolean admitted = SituationalBehaviorSource.isAdmissibleDuring(invite, null, true);

        // Assert
        assertFalse(admitted);
    }

    @Test
    void isAdmissibleDuring_admitsATierBelowDutyOutsideAReactiveActivity() {
        // Arrange
        SituationalRule invite = new FakeSituationalRule(SituationalTier.REACTIVE);

        // Act
        boolean admitted = SituationalBehaviorSource.isAdmissibleDuring(invite, null, false);

        // Assert
        assertTrue(admitted);
    }

    @Test
    void isAdmissibleDuring_refusesWhenTheRuleRefusesTheActivity() {
        // Arrange
        SituationalRule narrowed = new FakeSituationalRule(SituationalTier.EMERGENCY, false);

        // Act
        boolean admitted = SituationalBehaviorSource.isAdmissibleDuring(narrowed, null, false);

        // Assert
        assertFalse(admitted);
    }

    @Test
    void isConsiderable_refusesAFreeTimeRuleBelowDuty_whileAuthoredWorkHoldsResumePriority() {
        // Arrange
        SituationalRule reactive = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);
        SituationalRule opportunistic = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act and Assert
        assertFalse(SituationalBehaviorSource.isConsiderable(reactive, null, false, null, true));
        assertFalse(SituationalBehaviorSource.isConsiderable(opportunistic, null, false, null, true));
        assertTrue(SituationalBehaviorSource.isConsiderable(reactive, null, false, null, false));
        assertTrue(SituationalBehaviorSource.isConsiderable(opportunistic, null, false, null, false));
    }

    @Test
    void isConsiderable_neverHoldsBackADutyOrEmergencyFreeTimeRule() {
        // Arrange
        SituationalRule duty = new FakeSituationalRule(SituationalTier.DUTY, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);
        SituationalRule emergency = new FakeSituationalRule(SituationalTier.EMERGENCY, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act and Assert
        assertTrue(SituationalBehaviorSource.isConsiderable(duty, null, false, null, true));
        assertTrue(SituationalBehaviorSource.isConsiderable(emergency, null, false, null, true));
    }

    @Test
    void isConsiderable_neverHoldsBackARuleThatMayInterrupt() {
        // Arrange
        SituationalRule reactive = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);

        // Act and Assert
        assertTrue(SituationalBehaviorSource.isConsiderable(reactive, null, false, null, true));
    }

    @Test
    void isConsiderable_overAnInstalledSituationalRun_admitsOnlyAStrictlyHigherTierThatMayInterrupt() {
        // Arrange
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installSituationalRun(state, SituationalTier.OPPORTUNISTIC, at(TimeOfDay.AT_10_00));
        SituationalRule higher = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);
        SituationalRule sameTier = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);
        SituationalRule higherButWhenFree = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act and Assert
        assertTrue(SituationalBehaviorSource.isConsiderable(higher, null, false, state.installedRun(), false));
        assertFalse(SituationalBehaviorSource.isConsiderable(sameTier, null, false, state.installedRun(), false));
        assertFalse(SituationalBehaviorSource.isConsiderable(higherButWhenFree, null, false, state.installedRun(), false));
    }

    @Test
    void isConsiderable_overAnInstalledSituationalRun_refusesALowerTier() {
        // Arrange
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installSituationalRun(state, SituationalTier.DUTY, at(TimeOfDay.AT_10_00));
        SituationalRule lower = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);

        // Act and Assert
        assertFalse(SituationalBehaviorSource.isConsiderable(lower, null, false, state.installedRun(), false));
    }

    @ParameterizedTest
    @EnumSource(SituationalTier.class)
    void isConsiderable_overAnInterruptiblePlannedRun_admitsEveryTierThatMayInterrupt(SituationalTier tier) {
        // Arrange
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installPlannedRun(state, at(TimeOfDay.AT_10_00), null);
        SituationalRule mayInterrupt = new FakeSituationalRule(tier, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);

        // Act
        boolean considerable = SituationalBehaviorSource.isConsiderable(mayInterrupt, null, false, state.installedRun(), false);

        // Assert
        assertTrue(considerable);
    }

    @Test
    void isConsiderable_overAnInterruptiblePlannedRun_refusesARuleThatOnlyActsWhenFree() {
        // Arrange
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installPlannedRun(state, at(TimeOfDay.AT_10_00), null);
        SituationalRule whenFree = new FakeSituationalRule(SituationalTier.EMERGENCY, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act
        boolean considerable = SituationalBehaviorSource.isConsiderable(whenFree, null, false, state.installedRun(), false);

        // Assert
        assertFalse(considerable);
    }

    @Test
    void isConsiderable_overAProtectedPlannedRun_admitsOnlyEmergency() {
        // Arrange
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installProtectedPlannedRun(state, at(TimeOfDay.AT_10_00));
        SituationalRule duty = new FakeSituationalRule(SituationalTier.DUTY, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);
        SituationalRule emergency = new FakeSituationalRule(SituationalTier.EMERGENCY, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);

        // Act and Assert
        assertFalse(SituationalBehaviorSource.isConsiderable(duty, null, false, state.installedRun(), false));
        assertTrue(SituationalBehaviorSource.isConsiderable(emergency, null, false, state.installedRun(), false));
    }

    @Test
    void passesFitGate_refusesAFreeTimeRequestThatWouldOutlastTheNextAnchor() {
        // Arrange
        this.installAgendaWithAnchorsAtEightAndTen();
        long untilAnchor = at(TimeOfDay.AT_10_00) - at(TimeOfDay.AT_09_00);
        this.catalog.describing(KEY, (int) untilAnchor + 1);
        SituationalRule rule = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act
        boolean passes = SituationalBehaviorSource.passesFitGate(rule, new SituationalRequest.CatalogBehavior(KEY),
                this.catalog, this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertFalse(passes);
    }

    @Test
    void passesFitGate_admitsAFreeTimeRequestThatEndsExactlyAtTheNextAnchor() {
        // Arrange
        this.installAgendaWithAnchorsAtEightAndTen();
        long untilAnchor = at(TimeOfDay.AT_10_00) - at(TimeOfDay.AT_09_00);
        this.catalog.describing(KEY, (int) untilAnchor);
        SituationalRule rule = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act
        boolean passes = SituationalBehaviorSource.passesFitGate(rule, new SituationalRequest.CatalogBehavior(KEY),
                this.catalog, this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertTrue(passes);
    }

    @Test
    void passesFitGate_neverChecksDutyOrMayInterruptRules() {
        // Arrange
        this.installAgendaWithAnchorsAtEightAndTen();
        this.catalog.describing(KEY, Integer.MAX_VALUE / 2);
        SituationalRule duty = new FakeSituationalRule(SituationalTier.DUTY, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);
        SituationalRule interrupting = new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL);
        SituationalRequest request = new SituationalRequest.CatalogBehavior(KEY);

        // Act and Assert
        assertTrue(SituationalBehaviorSource.passesFitGate(duty, request, this.catalog, this.agenda, at(TimeOfDay.AT_09_00)));
        assertTrue(SituationalBehaviorSource.passesFitGate(interrupting, request, this.catalog, this.agenda, at(TimeOfDay.AT_09_00)));
    }

    @Test
    void passesFitGate_admitsABehaviorTheCatalogDoesNotDescribe_soTheExecutorRejectsIt() {
        // Arrange
        this.installAgendaWithAnchorsAtEightAndTen();
        SituationalRule rule = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act
        boolean passes = SituationalBehaviorSource.passesFitGate(rule, new SituationalRequest.CatalogBehavior(KEY),
                this.catalog, this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertTrue(passes);
    }

    @Test
    void passesFitGate_admitsAPreparedActionBecauseItHasNoEstimate() {
        // Arrange
        this.installAgendaWithAnchorsAtEightAndTen();
        SituationalRule rule = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);
        SituationalRequest prepared = new SituationalRequest.PreparedAction(null, ClockTicks.of(1));

        // Act
        boolean passes = SituationalBehaviorSource.passesFitGate(rule, prepared, this.catalog, this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertTrue(passes);
    }

    @Test
    void passesFitGate_admitsEveryRequestWhenNoAgendaIsInstalled() {
        // Arrange
        this.catalog.describing(KEY, Integer.MAX_VALUE / 2);
        SituationalRule rule = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC, SituationalAdmissionMode.WHEN_FREE, PROBE_INTERVAL);

        // Act
        boolean passes = SituationalBehaviorSource.passesFitGate(rule, new SituationalRequest.CatalogBehavior(KEY),
                this.catalog, this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertTrue(passes);
    }

    private void installAgendaWithAnchorsAtEightAndTen() {
        PlanningBundle bundle = AgendaTestBundles.bundleWithAnchors(0, TimeOfDay.AT_08_00, TimeOfDay.AT_10_00);
        this.agenda.install(bundle, this.catalog, AgendaTestBundles.rhythmOf(bundle),
                AgendaTestBundles.MINIMUM_BREAK, 0L, at(TimeOfDay.AT_09_00));
    }

    private SituationalRule ruleWithAttemptThrottle() {
        return new FakeSituationalRule(SituationalTier.REACTIVE, SituationalAdmissionMode.MAY_INTERRUPT, PROBE_INTERVAL)
                .withCadence(SituationalCadence.throttledAfterFailedAttempts(KEY, ClockTicksRange.of(THROTTLE)));
    }

    private void makeProbeDue(SituationalRule rule) {
        for (int tick = 0; tick < PROBE_INTERVAL.getTicks(); tick++) {
            this.clocks.advanceOneTick(List.of(rule));
        }
    }

}
