package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.agenda.AgendaTestBundles;
import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.application.ai.agenda.InstalledAgenda;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class VillagerDaySnapshotBuilderAgendaTest {

    private static final long GAME_TIME = 50_000L;
    private static final BehaviorInvocation FISH =
            new BehaviorInvocation(BehaviorKey.FISHING, "", InvocationArguments.NONE);

    private final AgendaExecutionState state = new AgendaExecutionState(new Random(1));

    @Test
    void todaysAgenda_isTheInstalledAgenda_whenItsPlanIsForTheClocksDay() {
        // Arrange
        InstalledAgenda agenda = this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)));

        // Act
        InstalledAgenda today = VillagerDaySnapshotBuilder.todaysAgendaOf(agenda, AgendaTestBundles.PLANNED_DAY);

        // Assert
        assertSame(agenda, today);
        assertEquals(agenda.getInstallationSerial(), VillagerDaySnapshotBuilder.planSerialOf(today));
    }

    @Test
    void todaysAgenda_isAbsentWithSerialZero_whenItsPlanIsForAnotherDay() {
        // Arrange
        InstalledAgenda agenda = this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)));

        // Act
        InstalledAgenda onNextDay = VillagerDaySnapshotBuilder.todaysAgendaOf(agenda,
                AgendaTestBundles.PLANNED_DAY + 1);
        InstalledAgenda onPreviousDay =
                VillagerDaySnapshotBuilder.todaysAgendaOf(agenda, AgendaTestBundles.PLANNED_DAY - 1);

        // Assert
        assertNull(onNextDay);
        assertNull(onPreviousDay);
        assertEquals(VillagerDaySnapshotBuilder.NO_PLAN_SERIAL, VillagerDaySnapshotBuilder.planSerialOf(onNextDay));
    }

    @Test
    void todaysAgenda_isAbsentWithSerialZero_whenNothingIsInstalled() {
        // Act
        InstalledAgenda today = VillagerDaySnapshotBuilder.todaysAgendaOf(null, AgendaTestBundles.PLANNED_DAY);

        // Assert
        assertNull(today);
        assertEquals(VillagerDaySnapshotBuilder.NO_PLAN_SERIAL, VillagerDaySnapshotBuilder.planSerialOf(today));
    }

    @Test
    void tomorrowsBundle_isTheStagedBundle_onlyWhenItIsForTheDayAfterTheClocksDay() {
        // Arrange
        PlanningBundle staged = bundleOf(block(TimeOfDay.AT_08_00, FISH));
        long stagedDay = staged.calendarDay();

        // Act
        PlanningBundle forTheNextDay = VillagerDaySnapshotBuilder.tomorrowsBundleOf(staged, stagedDay - 1);
        PlanningBundle forTheSameDay = VillagerDaySnapshotBuilder.tomorrowsBundleOf(staged, stagedDay);
        PlanningBundle forTwoDaysAhead = VillagerDaySnapshotBuilder.tomorrowsBundleOf(staged, stagedDay - 2);
        PlanningBundle nothingStaged = VillagerDaySnapshotBuilder.tomorrowsBundleOf(null, stagedDay - 1);

        // Assert
        assertSame(staged, forTheNextDay);
        assertNull(forTheSameDay);
        assertNull(forTwoDaysAhead);
        assertNull(nothingStaged);
    }

    @Test
    void standings_ofARunningAction_carryTheStartTheAgendaRecorded() {
        // Arrange
        InstalledAgenda agenda = this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)));
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        CivilDateTime startedAt = new CivilDateTime(at(TimeOfDay.AT_08_00) + 30);
        proposal.occurrence().reportAttemptStarted(GAME_TIME, startedAt);

        // Act
        VillagerDayBlockStanding standing = standingsAt(agenda, TimeOfDay.AT_08_00).getFirst();

        // Assert
        assertEquals(AgendaActionStanding.RUNNING, standing.actionStanding());
        assertEquals(startedAt, standing.actionStartedAt());
        assertNull(standing.outcome());
        assertNull(standing.actionEndedAt());
    }

    @Test
    void standings_ofAnEndedAction_carryTheOutcomeItsStartAndItsEnd() {
        // Arrange
        InstalledAgenda agenda = this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)));
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        CivilDateTime reportedStart = new CivilDateTime(at(TimeOfDay.AT_08_00));
        CivilDateTime outcomeStart = new CivilDateTime(at(TimeOfDay.AT_08_00) + 20);
        CivilDateTime end = new CivilDateTime(at(TimeOfDay.AT_08_00) + 400);
        proposal.occurrence().reportAttemptStarted(GAME_TIME, reportedStart);
        EndedAction ended = proposal.endedActionAt(ExecutionEndingReason.COMPLETED, outcomeStart, end, null);
        assertNotNull(ended);
        proposal.occurrence().reportAttemptEnded(ended.outcome(), GAME_TIME + 400);

        // Act
        VillagerDayBlockStanding standing = standingsAt(agenda, TimeOfDay.AT_10_00).getFirst();

        // Assert
        assertEquals(AgendaActionStanding.ENDED, standing.actionStanding());
        assertEquals(VillagerDayOutcome.FINISHED, standing.outcome());
        assertEquals(outcomeStart, standing.actionStartedAt());
        assertEquals(end, standing.actionEndedAt());
    }

    @Test
    void standings_ofAnActionThatFailedToStart_haveAnOutcomeAndEndButNoStart() {
        // Arrange
        InstalledAgenda agenda = this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)));
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        CivilDateTime end = new CivilDateTime(at(TimeOfDay.AT_08_00) + 5);
        EndedAction ended = proposal.endedActionAt(ExecutionEndingReason.PRECONDITIONS_FAILED, null, end, null);
        assertNotNull(ended);
        proposal.occurrence().reportAttemptEnded(ended.outcome(), GAME_TIME);

        // Act
        VillagerDayBlockStanding standing = standingsAt(agenda, TimeOfDay.AT_08_00).getFirst();

        // Assert
        assertEquals(VillagerDayOutcome.COULD_NOT, standing.outcome());
        assertEquals(end, standing.actionEndedAt());
        assertNull(standing.actionStartedAt());
    }

    @Test
    void standings_ofABlockWithNoAction_haveNoActionStanding_andOfAWaitingActionNoStart() {
        // Arrange
        InstalledAgenda agenda = this.install(
                bundleOf(block(TimeOfDay.AT_08_00, FISH), blockWithoutAction(TimeOfDay.AT_10_00)));

        // Act
        List<VillagerDayBlockStanding> standings = standingsAt(agenda, TimeOfDay.AT_08_00);

        // Assert
        assertEquals(2, standings.size());
        assertEquals(AgendaBlockPosition.CURRENT, standings.get(0).position());
        assertEquals(AgendaActionStanding.WAITING, standings.get(0).actionStanding());
        assertNull(standings.get(0).actionStartedAt());
        assertEquals(AgendaBlockPosition.AHEAD, standings.get(1).position());
        assertNull(standings.get(1).actionStanding());
        assertNull(standings.get(1).outcome());
    }

    private static List<VillagerDayBlockStanding> standingsAt(InstalledAgenda agenda, TimeOfDay dayTime) {
        return VillagerDaySnapshotBuilder.standingsOf(agenda, at(dayTime));
    }

    private InstalledAgenda install(PlanningBundle bundle) {
        this.state.install(bundle, new FixedDurationBehaviorCatalog(), AgendaTestBundles.rhythmOf(bundle),
                AgendaTestBundles.MINIMUM_BREAK, GAME_TIME, at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.state.getInstalledAgenda();
        assertNotNull(agenda);
        return agenda;
    }

    private ForegroundActionProposal.Planned nextProposal(TimeOfDay dayTime) {
        this.state.advanceBlocksAndPauses(GAME_TIME, at(dayTime), null, null, false);
        ForegroundActionProposal.Planned proposal = this.state.nextProposal(GAME_TIME, at(dayTime), null, null, true);
        assertNotNull(proposal);
        return proposal;
    }

    private static PlanningBundle bundleOf(AgendaBlock... blocks) {
        return AgendaTestBundles.bundleOf(blocks);
    }

    private static AgendaBlock block(TimeOfDay anchor, BehaviorInvocation action) {
        return AgendaTestBundles.blockAt(anchor).action(action).build();
    }

    private static AgendaBlock blockWithoutAction(TimeOfDay anchor) {
        return AgendaTestBundles.blockAt(anchor).build();
    }

}
