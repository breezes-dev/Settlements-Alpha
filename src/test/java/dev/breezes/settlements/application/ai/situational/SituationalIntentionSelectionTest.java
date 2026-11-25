package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFactsTestSupport;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.planning.invocation.TargetTypeFilter;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.domain.time.GameTicks;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static dev.breezes.settlements.application.ai.situational.SituationalIntentionState.compile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SituationalIntentionSelectionTest {

    private static final BehaviorKey REPAIR = BehaviorKey.of("test_repair");
    private static final BehaviorKey HELP = BehaviorKey.of("test_help");
    private static final BehaviorKey HUNGER = BehaviorKey.of("test_hunger");
    private static final ClockTicks PROBE_INTERVAL = ClockTicks.of(8);
    private static final ClockTicks THROTTLE = ClockTicks.of(20);
    private static final long GAME_TIME = 500L;
    private static final long SEED = 7L;

    private final FixedDurationBehaviorCatalog catalog = new FixedDurationBehaviorCatalog();
    private final SituationalIntentionState intentions = new SituationalIntentionState();
    private final SituationalProbeClocks clocks = new SituationalProbeClocks(new Random(SEED));
    private final BehaviorCadenceFacts facts = new BehaviorCadenceFacts(new Random(SEED));
    private final AgendaExecutionState agenda = new AgendaExecutionState(new Random(SEED));

    @Test
    void rejectsAnInvocationWithoutAnIntentionRule() {
        // Arrange
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC);
        SituationalIntentionRules rules = this.rules(repair);
        BehaviorInvocation adopted = invocation(REPAIR, "Repair a sentinel");
        this.intentions.install(compile(List.of(adopted), rules));
        BehaviorInvocation unsupported = invocation(HELP, "Help a neighbor");

        // Act
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> this.intentions.install(compile(List.of(unsupported), rules)));

        // Assert
        assertTrue(failure.getMessage().contains(unsupported.behaviorKey().id()));
        assertSame(adopted, this.intentions.intentionsInTier(SituationalTier.OPPORTUNISTIC).getFirst().invocation());
    }

    @Test
    void clearingAdoptedIntentionsLeavesNoEligibleProposal() {
        // Arrange
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC);
        SituationalIntentionRules rules = this.rules(repair);
        this.intentions.install(compile(List.of(invocation(REPAIR, "Repair a sentinel")), rules));
        SituationalBehaviorSource source = this.source(List.of(), rules);
        this.advance(source, PROBE_INTERVAL.getTicks());
        assertNotNull(this.propose(source, GAME_TIME));
        this.advance(source, PROBE_INTERVAL.getTicks());

        // Act
        this.intentions.clear();
        ForegroundActionProposal.SituationalProposal proposal = this.propose(source, GAME_TIME + PROBE_INTERVAL.getTicks());

        // Assert
        assertNull(proposal);
        assertTrue(this.clocks.isDue(repair));
    }

    @Test
    void aRegisteredRuleIsNeverProbedWhenThePlanOmitsItsBehavior() {
        // Arrange
        FakeIntentionSituationalRule omitted = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC);
        FakeIntentionSituationalRule included = this.rule(HELP, SituationalTier.OPPORTUNISTIC).withTrigger(invocation -> false);
        SituationalIntentionRules rules = this.rules(omitted, included);
        this.intentions.install(compile(List.of(invocation(HELP, "Help a neighbor")), rules));
        SituationalBehaviorSource source = this.source(List.of(), rules);
        this.advance(source, PROBE_INTERVAL.getTicks());

        // Act
        ForegroundActionProposal.SituationalProposal proposal = this.propose(source, GAME_TIME);

        // Assert
        assertNull(proposal);
        assertTrue(this.clocks.isDue(omitted));
    }

    @Test
    void codeOwnedRulesRunBeforeAnyAdoptedEntryInTheSameTier() {
        // Arrange
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC);
        FakeSituationalRule hunger = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC).withRequest(HUNGER);
        SituationalIntentionRules rules = this.rules(repair);
        this.intentions.install(compile(List.of(invocation(REPAIR, "Repair a sentinel")), rules));
        SituationalBehaviorSource source = this.source(List.of(hunger), rules);
        this.advance(source, PROBE_INTERVAL.getTicks());

        // Act
        ForegroundActionProposal.SituationalProposal proposal = this.propose(source, GAME_TIME);

        // Assert
        assertNotNull(proposal);
        assertEquals(HUNGER, proposal.behaviorKey());
    }

    @Test
    void reversingTheAdoptedOrderReversesTheWinnerWithinATier() {
        // Arrange
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC);
        FakeIntentionSituationalRule help = this.rule(HELP, SituationalTier.OPPORTUNISTIC);
        SituationalIntentionRules rules = this.rules(repair, help);
        BehaviorInvocation firstRepair = invocation(REPAIR, "Repair a sentinel");
        BehaviorInvocation firstHelp = invocation(HELP, "Help a neighbor");
        SituationalBehaviorSource source = this.source(List.of(), rules);

        // Act
        this.intentions.install(compile(List.of(firstRepair, firstHelp), rules));
        this.advance(source, PROBE_INTERVAL.getTicks());
        ForegroundActionProposal.SituationalProposal repairFirst = this.propose(source, GAME_TIME);
        this.intentions.install(compile(List.of(firstHelp, firstRepair), rules));
        this.advance(source, PROBE_INTERVAL.getTicks());
        ForegroundActionProposal.SituationalProposal helpFirst = this.propose(source, GAME_TIME + PROBE_INTERVAL.getTicks());

        // Assert
        assertNotNull(repairFirst);
        assertNotNull(helpFirst);
        assertEquals(REPAIR, repairFirst.behaviorKey());
        assertEquals(HELP, helpFirst.behaviorKey());
    }

    @Test
    void higherTierIntentionRunsBeforeLowerTierCodeAndEarlierPlanEntries() {
        // Arrange
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.DUTY);
        FakeIntentionSituationalRule help = this.rule(HELP, SituationalTier.OPPORTUNISTIC);
        FakeSituationalRule hunger = new FakeSituationalRule(SituationalTier.OPPORTUNISTIC).withRequest(HUNGER);
        SituationalIntentionRules rules = this.rules(repair, help);
        this.intentions.install(compile(List.of(invocation(HELP, "Help a neighbor"), invocation(REPAIR, "Repair a sentinel")), rules));
        SituationalBehaviorSource source = this.source(List.of(hunger), rules);
        this.advance(source, PROBE_INTERVAL.getTicks());

        // Act
        ForegroundActionProposal.SituationalProposal proposal = this.propose(source, GAME_TIME);

        // Assert
        assertNotNull(proposal);
        assertEquals(REPAIR, proposal.behaviorKey());
    }

    @Test
    void aMissStillLetsTheNextEntryOfTheSameRuleUseThatTicksProbe() {
        // Arrange
        BehaviorInvocation noMatch = invocation(REPAIR, "First intention finds nothing");
        InvocationArguments arguments = new InvocationArguments(new TargetTypeFilter(Set.of(), Set.of()));
        BehaviorInvocation match = new BehaviorInvocation(REPAIR, "Second intention finds a golem", arguments);
        List<BehaviorInvocation> probed = new ArrayList<>();
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC).withTrigger(invocation -> {
            probed.add(invocation);
            return invocation == match;
        });
        SituationalIntentionRules rules = this.rules(repair);
        this.intentions.install(compile(List.of(noMatch, match), rules));
        SituationalBehaviorSource source = this.source(List.of(), rules);
        this.advance(source, PROBE_INTERVAL.getTicks());

        // Act
        ForegroundActionProposal.SituationalProposal proposal = this.propose(source, GAME_TIME);

        // Assert
        ForegroundActionProposal.SituationalCatalog selected =
                assertInstanceOf(ForegroundActionProposal.SituationalCatalog.class, proposal);
        assertEquals(List.of(noMatch, match), probed);
        assertSame(repair, selected.rule());
        assertEquals("Second intention finds a golem", selected.invocation().reason());
        assertSame(arguments, selected.invocation().arguments());
        assertFalse(this.clocks.isDue(repair));
    }

    @Test
    void aSkippedProbeKeepsItsOriginalDueTick() {
        // Arrange
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC);
        SituationalIntentionRules rules = this.rules(repair);
        this.intentions.install(compile(List.of(invocation(REPAIR, "Repair a sentinel")), rules));
        SituationalBehaviorSource source = this.source(List.of(), rules);
        this.advance(source, PROBE_INTERVAL.getTicks());
        assertNotNull(this.propose(source, GAME_TIME));

        // Act
        long nextDue = GAME_TIME + PROBE_INTERVAL.getTicks();
        this.advance(source, PROBE_INTERVAL.getTicks() - 1);
        ForegroundActionProposal.SituationalProposal tooEarly = this.propose(source, nextDue - 1);
        this.advance(source, 1);
        ForegroundActionProposal.SituationalProposal due = this.propose(source, nextDue);

        // Assert
        assertNull(tooEarly);
        assertNotNull(due);
    }

    @Test
    void aReplacementChangesCandidatesWhileKeepingTheirClockAndAttemptThrottle() {
        // Arrange
        FakeIntentionSituationalRule repair = this.rule(REPAIR, SituationalTier.OPPORTUNISTIC)
                .withCadence(SituationalCadence.throttledAfterFailedAttempts(REPAIR, ClockTicksRange.of(THROTTLE)));
        FakeIntentionSituationalRule help = this.rule(HELP, SituationalTier.OPPORTUNISTIC);
        SituationalIntentionRules rules = this.rules(repair, help);
        this.intentions.install(compile(List.of(invocation(REPAIR, "Old repair reason"), invocation(HELP, "Help a neighbor")), rules));
        SituationalBehaviorSource source = this.source(List.of(), rules);
        this.advance(source, PROBE_INTERVAL.getTicks());
        assertEquals(REPAIR, assertInstanceOf(ForegroundActionProposal.SituationalCatalog.class,
                this.propose(source, GAME_TIME)).behaviorKey());
        BehaviorCadenceFactsTestSupport.record(this.facts, REPAIR, CadenceFactKind.ATTEMPT_FAILED, GAME_TIME);
        this.advance(source, PROBE_INTERVAL.getTicks() - 1);

        // Act
        BehaviorInvocation replacement = invocation(REPAIR, "New repair reason");
        this.intentions.install(compile(List.of(replacement), rules));
        boolean dueImmediatelyAfterReplacing = this.clocks.isDue(repair);
        this.advance(source, 1);
        boolean dueOnSchedule = this.clocks.isDue(repair);
        ForegroundActionProposal.SituationalProposal waiting = this.propose(source, GAME_TIME + PROBE_INTERVAL.getTicks());
        this.advance(source, THROTTLE.getTicks() - PROBE_INTERVAL.getTicks());
        ForegroundActionProposal.SituationalProposal afterThrottle = this.propose(source, GAME_TIME + THROTTLE.getTicks());

        // Assert
        assertFalse(dueImmediatelyAfterReplacing);
        assertTrue(dueOnSchedule);
        assertNull(waiting);
        assertSame(replacement, assertInstanceOf(ForegroundActionProposal.SituationalCatalog.class, afterThrottle).invocation());
    }

    private FakeIntentionSituationalRule rule(BehaviorKey key, SituationalTier tier) {
        this.catalog.describing(BehaviorPlanningMetadata.builder()
                .key(key)
                .planUse(InvocationUse.SITUATIONAL)
                .estimatedDuration(GameTicks.of(1))
                .build());
        return new FakeIntentionSituationalRule(key, tier, PROBE_INTERVAL);
    }

    private SituationalIntentionRules rules(IntentionSituationalRule... rules) {
        return new SituationalIntentionRules(Set.of(rules), this.catalog);
    }

    private SituationalBehaviorSource source(List<CodeOwnedSituationalRule> codeOwnedRules, SituationalIntentionRules intentionRules) {
        return new SituationalBehaviorSource(codeOwnedRules, intentionRules, this.catalog);
    }

    private void advance(SituationalBehaviorSource source, long ticks) {
        for (long tick = 0; tick < ticks; tick++) {
            source.advanceProbeClocks(this.clocks);
        }
    }

    @Nullable
    private ForegroundActionProposal.SituationalProposal propose(SituationalBehaviorSource source, long gameTime) {
        return source.propose(null, null, null, false, null, false, gameTime, 0L, this.intentions, this.clocks, this.facts, this.agenda);
    }

    private static BehaviorInvocation invocation(BehaviorKey key, String reason) {
        return new BehaviorInvocation(key, reason, InvocationArguments.NONE);
    }

}
