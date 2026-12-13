package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.agenda.AgendaTestBundles;
import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.application.ai.situational.FakeSituationalRule;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Random;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ForegroundActionCivilCapTest {

    private static final BehaviorInvocation INVOCATION =
            new BehaviorInvocation(BehaviorKey.of("test_behavior"), "", InvocationArguments.NONE);
    private static final int LATENESS_MINUTES = 30;
    // Thirty civil minutes expressed as civil ticks.
    private static final long LATENESS_TICKS = 500;

    private final AgendaExecutionState agenda = new AgendaExecutionState(new Random(1));

    @Test
    void civilCapFor_aPlannedRunIsCappedAtTheFirstAnchorAfterItsStart() {
        // Arrange
        this.installAnchors(TimeOfDay.AT_08_00, TimeOfDay.AT_10_00, TimeOfDay.AT_14_00);

        // Act
        CivilDateTime cap = ForegroundActionExecutionState.civilCapFor(plannedProposal(), this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_10_00) + LATENESS_TICKS), cap);
    }

    @ParameterizedTest
    @EnumSource(value = SituationalTier.class, names = {"REACTIVE", "OPPORTUNISTIC"})
    void civilCapFor_anOrdinarySituationalRunIsCapped(SituationalTier tier) {
        // Arrange
        this.installAnchors(TimeOfDay.AT_08_00, TimeOfDay.AT_10_00);

        // Act
        CivilDateTime cap = ForegroundActionExecutionState.civilCapFor(situationalProposal(tier), this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_10_00) + LATENESS_TICKS), cap);
    }

    @ParameterizedTest
    @EnumSource(value = SituationalTier.class, names = {"DUTY", "EMERGENCY"})
    void civilCapFor_aDutyOrEmergencyRunIsNotCapped(SituationalTier tier) {
        // Arrange
        this.installAnchors(TimeOfDay.AT_08_00, TimeOfDay.AT_10_00);

        // Act
        CivilDateTime cap = ForegroundActionExecutionState.civilCapFor(situationalProposal(tier), this.agenda, at(TimeOfDay.AT_09_00));

        // Assert
        assertNull(cap);
    }

    @Test
    void civilCapFor_aRunStartingAtOrAfterBedtimeIsNotCapped() {
        // Arrange
        this.installAnchors(TimeOfDay.AT_08_00);

        // Act and Assert
        assertNull(ForegroundActionExecutionState.civilCapFor(plannedProposal(), this.agenda, at(TimeOfDay.AT_21_00)));
        assertNull(ForegroundActionExecutionState.civilCapFor(situationalProposal(SituationalTier.REACTIVE), this.agenda,
                at(TimeOfDay.AT_22_00)));
    }

    @Test
    void civilCapFor_withNoAgendaInstalled_isAbsent() {
        // Act and Assert
        assertNull(ForegroundActionExecutionState.civilCapFor(plannedProposal(), this.agenda, at(TimeOfDay.AT_09_00)));
        assertNull(ForegroundActionExecutionState.civilCapFor(situationalProposal(SituationalTier.REACTIVE), this.agenda,
                at(TimeOfDay.AT_09_00)));
    }

    // ---- shortening an installed run ----

    @Test
    void shortenCivilCapToAgendaCap_stopsARunThatStartedBeforeANewStrictBlock_whenTheBlockIsAdoptedLate() {
        // Arrange — a run began at 10:00 under no cap, and a replacement with a strict noon block is adopted at 12:10
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installPlannedRun(state, at(TimeOfDay.AT_10_00), null);
        this.installAnchorsAt(at(TimeOfDay.AT_12_00) + 170, TimeOfDay.AT_12_00, TimeOfDay.AT_14_00);

        // Act
        state.shortenCivilCapToAgendaCap(this.agenda);

        // Assert — the cap is the noon anchor, as for a run that began at 10:00 under that agenda
        assertNull(InstalledRunFixtures.endingReasonAt(state, at(TimeOfDay.AT_12_00) - 1));
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED,
                InstalledRunFixtures.endingReasonAt(state, at(TimeOfDay.AT_12_00)));
    }

    @Test
    void shortenCivilCapToAgendaCap_keepsTheEarlierCap_whenTheNewAgendaCapIsLater() {
        // Arrange — the run holds a 10:00 cap, and the replacement has no anchor before 14:00
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installPlannedRun(state, at(TimeOfDay.AT_09_00), new CivilDateTime(at(TimeOfDay.AT_10_00)));
        this.installAnchorsAt(at(TimeOfDay.AT_09_00), TimeOfDay.AT_14_00);

        // Act
        state.shortenCivilCapToAgendaCap(this.agenda);

        // Assert
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED,
                InstalledRunFixtures.endingReasonAt(state, at(TimeOfDay.AT_10_00)));
    }

    @Test
    void shortenCivilCapToAgendaCap_keepsTheExistingCap_whenTheNewBedtimeMakesTheStartANightStart() {
        // Arrange — the run holds a 23:00 cap from its 22:00 start, and the replacement's 21:00 bedtime makes that start
        // a night start, which the agenda does not cap
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installPlannedRun(state, at(TimeOfDay.AT_22_00), new CivilDateTime(at(TimeOfDay.AT_23_00)));
        this.installAnchorsAt(at(TimeOfDay.AT_22_00) + 100, TimeOfDay.AT_08_00);

        // Act
        state.shortenCivilCapToAgendaCap(this.agenda);

        // Assert — neither cut at the new bedtime nor uncapped
        assertNull(InstalledRunFixtures.endingReasonAt(state, at(TimeOfDay.AT_23_00) - 1));
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED,
                InstalledRunFixtures.endingReasonAt(state, at(TimeOfDay.AT_23_00)));
    }

    @ParameterizedTest
    @EnumSource(value = SituationalTier.class, names = {"DUTY", "EMERGENCY"})
    void shortenCivilCapToAgendaCap_leavesAnExemptRunUncapped(SituationalTier tier) {
        // Arrange
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installSituationalRun(state, tier, at(TimeOfDay.AT_10_00));
        this.installAnchorsAt(at(TimeOfDay.AT_12_00) + 170, TimeOfDay.AT_12_00);

        // Act
        state.shortenCivilCapToAgendaCap(this.agenda);

        // Assert
        assertNull(InstalledRunFixtures.endingReasonAt(state, at(TimeOfDay.AT_12_00) + 1));
    }

    @Test
    void shortenCivilCapToAgendaCap_leavesARunThatStartedAtNightUncapped() {
        // Arrange — the run began after the 21:00 bedtime, so the agenda supplies no cap for it
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        InstalledRunFixtures.installPlannedRun(state, at(TimeOfDay.AT_22_00), null);
        this.installAnchorsAt(at(TimeOfDay.AT_22_00), TimeOfDay.AT_08_00);

        // Act
        state.shortenCivilCapToAgendaCap(this.agenda);

        // Assert
        assertNull(InstalledRunFixtures.endingReasonAt(state, at(TimeOfDay.AT_22_00) + 500));
    }

    @Test
    void shortenCivilCapToAgendaCap_whenNoRunIsInstalled_doesNothing() {
        // Arrange
        ForegroundActionExecutionState state = InstalledRunFixtures.newState();
        this.installAnchorsAt(at(TimeOfDay.AT_08_00), TimeOfDay.AT_08_00);

        // Act
        state.shortenCivilCapToAgendaCap(this.agenda);

        // Assert
        assertFalse(state.hasInstalledRun());
    }

    private void installAnchorsAt(long installDayTime, TimeOfDay... anchors) {
        PlanningBundle bundle = AgendaTestBundles.bundleWithAnchors(0, anchors);
        this.agenda.install(bundle, new FixedDurationBehaviorCatalog(), AgendaTestBundles.rhythmOf(bundle),
                AgendaTestBundles.MINIMUM_BREAK, 0L, installDayTime);
    }

    private void installAnchors(TimeOfDay... anchors) {
        PlanningBundle bundle = AgendaTestBundles.bundleWithAnchors(LATENESS_MINUTES, anchors);
        this.agenda.install(bundle, new FixedDurationBehaviorCatalog(), AgendaTestBundles.rhythmOf(bundle),
                AgendaTestBundles.MINIMUM_BREAK, 0L, at(TimeOfDay.AT_08_00));
    }

    private static ForegroundActionProposal plannedProposal() {
        return new ForegroundActionProposal.Planned(INVOCATION, ExecutionOrigin.PLANNED_BLOCK_ACTION,
                new PlannedOccurrence() {
                    @Override
                    public void reportAttemptStarted(long gameTime, CivilDateTime startedAt) {
                    }

                    @Override
                    public void reportAttemptEnded(ExecutionOutcome outcome, long gameTime) {
                    }
                }, 1);
    }

    private static ForegroundActionProposal situationalProposal(SituationalTier tier) {
        return new ForegroundActionProposal.SituationalCatalog(new FakeSituationalRule(tier), INVOCATION, null);
    }

}
