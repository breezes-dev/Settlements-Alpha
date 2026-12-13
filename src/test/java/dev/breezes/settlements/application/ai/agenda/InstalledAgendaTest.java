package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.blockAt;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.bundleOf;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.bundleWithSleepOffset;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.outcomesOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstalledAgendaTest {

    private static final long START_GAME_TIME = 50_000L;
    private static final CivilDateTime STARTED_AT = new CivilDateTime(at(TimeOfDay.AT_08_00));
    // The offset puts bedtime before the final block's anchor so its window has no waking time
    private static final GameTicks EARLY_BIRD_OFFSET = GameTicks.of(-600);

    private static final BehaviorInvocation FISH = behavior(BehaviorKey.FISHING);
    private static final BehaviorInvocation GIFT = behavior(BehaviorKey.DONATE_EMERALDS);

    private final AgendaExecutionState state = new AgendaExecutionState(new Random(1));

    @Test
    void exposesTheBundleAndInstallationTime_andPositionsBlocksAtInstallation() {
        // Arrange
        PlanningBundle bundle = bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT));

        // Act
        this.install(bundle, at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();

        // Assert
        assertSame(bundle, agenda.getBundle());
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_08_00)), agenda.getInstalledAt());
        assertEquals(2, agenda.getBlockCount());
        assertEquals(AgendaBlockPosition.CURRENT, agenda.positionOf(0));
        assertEquals(AgendaBlockPosition.AHEAD, agenda.positionOf(1));
        assertEquals(at(TimeOfDay.AT_08_00), agenda.windowStartDayTime(0));
        assertEquals(at(TimeOfDay.AT_10_00), agenda.windowEndDayTime(0));
        assertEquals(at(TimeOfDay.AT_10_00), agenda.windowStartDayTime(1));
    }

    @Test
    void countsEachWindowBoundaryAtOrBeforeTheClock_andFallsWhenTheClockIsSetBack() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        long firstStart = agenda.windowStartDayTime(0);
        long firstEnd = agenda.windowEndDayTime(0);
        long lastEnd = agenda.windowEndDayTime(1);

        // Act
        int beforeEverything = agenda.windowBoundariesPassedAt(firstStart - 1);
        int atFirstStart = agenda.windowBoundariesPassedAt(firstStart);
        int justBeforeFirstEnd = agenda.windowBoundariesPassedAt(firstEnd - 1);
        int atFirstEnd = agenda.windowBoundariesPassedAt(firstEnd);
        int atLastEnd = agenda.windowBoundariesPassedAt(lastEnd);
        int afterSetBack = agenda.windowBoundariesPassedAt(firstStart - 1);

        // Assert
        assertEquals(0, beforeEverything);
        assertEquals(1, atFirstStart);
        assertEquals(1, justBeforeFirstEnd);
        // The second block starts when the first ends
        assertEquals(3, atFirstEnd);
        assertEquals(4, atLastEnd);
        assertEquals(0, afterSetBack);
    }

    @Test
    void givesEachInstallationADistinctRisingSerialAboveZero() {
        // Arrange
        PlanningBundle bundle = bundleOf(block(TimeOfDay.AT_08_00, FISH));

        // Act
        this.install(bundle, at(TimeOfDay.AT_08_00));
        InstalledAgenda first = this.agenda();
        this.install(bundle, at(TimeOfDay.AT_08_00));
        InstalledAgenda second = this.agenda();

        // Assert
        assertTrue(first.getInstallationSerial() > 0);
        assertTrue(second.getInstallationSerial() > first.getInstallationSerial());
    }

    @Test
    void skipsBlocksWhoseWindowWasOverAtInstallation_withNoOutcome() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)), at(TimeOfDay.AT_11_00));
        InstalledAgenda agenda = this.agenda();

        // Act
        AgendaActionStanding skippedBeforeItsWindow = agenda.actionStandingAt(0, at(TimeOfDay.AT_07_00));
        AgendaActionStanding skipped = agenda.actionStandingAt(0, at(TimeOfDay.AT_11_00));
        AgendaActionStanding skippedLater = agenda.actionStandingAt(0, at(TimeOfDay.AT_20_00));

        // Assert
        assertEquals(AgendaActionStanding.SKIPPED_AT_INSTALLATION, skippedBeforeItsWindow);
        assertEquals(AgendaActionStanding.SKIPPED_AT_INSTALLATION, skipped);
        assertEquals(AgendaActionStanding.SKIPPED_AT_INSTALLATION, skippedLater);
        assertEquals(AgendaBlockPosition.RESOLVED, agenda.positionOf(0));
        assertNull(agenda.actionOutcomeOf(0));
        assertEquals(AgendaBlockPosition.CURRENT, agenda.positionOf(1));
        assertEquals(AgendaActionStanding.WAITING, agenda.actionStandingAt(1, at(TimeOfDay.AT_11_00)));
    }

    @Test
    void standsRunningFromTheStartReport_andEndedWithTheReportedOutcomeObjectAfterIt() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        ExecutionOutcome outcome = endedOutcome(proposal, ExecutionEndingReason.COMPLETED);

        // Act
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);
        AgendaActionStanding whileRunning = agenda.actionStandingAt(0, at(TimeOfDay.AT_08_00));
        ExecutionOutcome outcomeWhileRunning = agenda.actionOutcomeOf(0);
        proposal.occurrence().reportAttemptEnded(outcome, START_GAME_TIME + 100);

        // Assert
        assertEquals(AgendaActionStanding.RUNNING, whileRunning);
        assertNull(outcomeWhileRunning);
        assertEquals(AgendaActionStanding.ENDED, agenda.actionStandingAt(0, at(TimeOfDay.AT_08_00)));
        assertSame(outcome, agenda.actionOutcomeOf(0));
    }

    @Test
    void standsEndedWithTheFailureOutcome_whenTheActionFailedToStart() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        ExecutionOutcome outcome = endedOutcome(proposal, ExecutionEndingReason.PRECONDITIONS_FAILED);

        // Act
        proposal.occurrence().reportAttemptEnded(outcome, START_GAME_TIME);

        // Assert
        assertEquals(AgendaActionStanding.ENDED, agenda.actionStandingAt(0, at(TimeOfDay.AT_08_00)));
        assertSame(outcome, agenda.actionOutcomeOf(0));
    }

    @Test
    void keepsTheFirstOutcomeAndTheVersion_whenTheEndReportsTwice() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        ExecutionOutcome first = endedOutcome(proposal, ExecutionEndingReason.COMPLETED);
        ExecutionOutcome second = endedOutcome(proposal, ExecutionEndingReason.RUN_CEILING_REACHED);
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);
        proposal.occurrence().reportAttemptEnded(first, START_GAME_TIME + 100);
        int versionAfterFirst = agenda.getProgressVersion();

        // Act
        proposal.occurrence().reportAttemptEnded(second, START_GAME_TIME + 200);
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME + 300, STARTED_AT);

        // Assert
        assertSame(first, agenda.actionOutcomeOf(0));
        assertEquals(AgendaActionStanding.ENDED, agenda.actionStandingAt(0, at(TimeOfDay.AT_08_00)));
        assertEquals(versionAfterFirst, agenda.getProgressVersion());
    }

    @Test
    void recordsTheSameOutcomeObjectItQueues_whenTheCurrentBlockExpires() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();

        // Act
        this.advance(TimeOfDay.AT_10_00);
        List<ExecutionOutcome> queued = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(1, queued.size());
        assertSame(queued.getFirst(), agenda.actionOutcomeOf(0));
        assertEquals(StartWindowExpiryCause.EARLIER_PLANNED_WORK, queued.getFirst().startWindowExpiryCause());
        assertEquals(AgendaActionStanding.ENDED, agenda.actionStandingAt(0, at(TimeOfDay.AT_10_00)));
        assertEquals(AgendaBlockPosition.RESOLVED, agenda.positionOf(0));
        assertEquals(AgendaBlockPosition.CURRENT, agenda.positionOf(1));
    }

    @Test
    void recordsTheSameOutcomeObjectItQueues_whenABlockExpiresWithoutEverBecomingCurrent() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)), at(TimeOfDay.AT_07_00));
        InstalledAgenda agenda = this.agenda();

        // Act
        this.advance(TimeOfDay.AT_11_00);
        List<ExecutionOutcome> queued = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(1, queued.size());
        assertSame(queued.getFirst(), agenda.actionOutcomeOf(0));
        assertEquals(StartWindowExpiryCause.CLOCK_ADVANCED_PAST_BLOCK, queued.getFirst().startWindowExpiryCause());
        assertEquals(AgendaActionStanding.ENDED, agenda.actionStandingAt(0, at(TimeOfDay.AT_11_00)));
        assertEquals(AgendaBlockPosition.RESOLVED, agenda.positionOf(0));
    }

    @Test
    void recordsTheEnding_whenARunOutlastsItsBlock() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);
        this.advance(TimeOfDay.AT_11_00);
        int versionWhileOutlasting = agenda.getProgressVersion();
        ExecutionOutcome outcome = endedOutcome(proposal, ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED);

        // Act
        AgendaActionStanding whileOutlasting = agenda.actionStandingAt(0, at(TimeOfDay.AT_11_00));
        proposal.occurrence().reportAttemptEnded(outcome, START_GAME_TIME + 9_000);

        // Assert
        assertEquals(AgendaBlockPosition.RESOLVED, agenda.positionOf(0));
        assertEquals(AgendaActionStanding.RUNNING, whileOutlasting);
        assertTrue(this.state.takeExpiredActions().isEmpty());
        assertEquals(AgendaActionStanding.ENDED, agenda.actionStandingAt(0, at(TimeOfDay.AT_11_00)));
        assertSame(outcome, agenda.actionOutcomeOf(0));
        assertTrue(agenda.getProgressVersion() > versionWhileOutlasting);
    }

    @Test
    void sendsAReplacedAgendasReportsOnlyToTheReplacedAgenda() {
        // Arrange
        PlanningBundle bundle = bundleOf(block(TimeOfDay.AT_08_00, FISH));
        this.install(bundle, at(TimeOfDay.AT_08_00));
        InstalledAgenda replaced = this.agenda();
        ForegroundActionProposal.Planned outgoing = this.nextProposal(TimeOfDay.AT_08_00);
        outgoing.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);
        this.install(bundle, at(TimeOfDay.AT_08_00));
        InstalledAgenda replacement = this.agenda();
        int replacementVersion = replacement.getProgressVersion();
        ExecutionOutcome outcome = endedOutcome(outgoing, ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION);

        // Act
        outgoing.occurrence().reportAttemptEnded(outcome, START_GAME_TIME + 50);

        // Assert
        assertNotSame(replaced, replacement);
        assertSame(outcome, replaced.actionOutcomeOf(0));
        assertEquals(AgendaActionStanding.ENDED, replaced.actionStandingAt(0, at(TimeOfDay.AT_08_00)));
        assertNull(replacement.actionOutcomeOf(0));
        assertEquals(AgendaActionStanding.WAITING, replacement.actionStandingAt(0, at(TimeOfDay.AT_08_00)));
        assertEquals(replacementVersion, replacement.getProgressVersion());
        assertSame(replacement, this.state.getInstalledAgenda());
    }

    @Test
    void reportsNoStanding_forABlockWithNoAction() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_10_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();

        // Act / Assert
        assertNull(agenda.actionStandingAt(0, at(TimeOfDay.AT_08_00)));
        assertNull(agenda.actionOutcomeOf(0));
    }

    @Test
    void classifiesAroundTheCurrentBlocksWindowEdges() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        long start = agenda.windowStartDayTime(0);
        long end = agenda.windowEndDayTime(0);

        // Act / Assert
        assertEquals(AgendaActionStanding.UPCOMING, agenda.actionStandingAt(0, start - 1));
        assertEquals(AgendaActionStanding.WAITING, agenda.actionStandingAt(0, start));
        assertEquals(AgendaActionStanding.WAITING, agenda.actionStandingAt(0, end - 1));
        assertEquals(AgendaActionStanding.AGENDA_BEHIND_THE_CLOCK, agenda.actionStandingAt(0, end));
    }

    @Test
    void classifiesAnAheadBlockAsUpcomingThenBehindTheClock_whenTheAgendaHasNotCaughtUp() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        long start = agenda.windowStartDayTime(1);

        // Act / Assert
        assertEquals(AgendaActionStanding.UPCOMING, agenda.actionStandingAt(1, start - 1));
        assertEquals(AgendaActionStanding.AGENDA_BEHIND_THE_CLOCK, agenda.actionStandingAt(1, start));
        assertEquals(AgendaActionStanding.AGENDA_BEHIND_THE_CLOCK, agenda.actionStandingAt(1, at(TimeOfDay.AT_20_00)));
    }

    @Test
    void classifiesAnAheadBlockAsWaiting_whenItBecomesCurrentInItsWindow() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        assertEquals(AgendaActionStanding.AGENDA_BEHIND_THE_CLOCK, agenda.actionStandingAt(1, at(TimeOfDay.AT_10_00)));

        // Act
        this.advance(TimeOfDay.AT_10_00);

        // Assert
        assertEquals(AgendaActionStanding.WAITING, agenda.actionStandingAt(1, at(TimeOfDay.AT_10_00)));
    }

    @Test
    void classifiesTheCurrentBlockAsUpcoming_afterTheClockRewindsBeforeItsWindow() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();

        // Act
        this.advance(TimeOfDay.AT_07_00);

        // Assert
        assertEquals(AgendaBlockPosition.CURRENT, agenda.positionOf(0));
        assertEquals(AgendaActionStanding.UPCOMING, agenda.actionStandingAt(0, at(TimeOfDay.AT_07_00)));
    }

    @Test
    void keepsAResolvedBlockResolvedAndEnded_afterTheClockRewinds() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        this.advance(TimeOfDay.AT_10_00);
        ExecutionOutcome expiry = agenda.actionOutcomeOf(0);

        // Act
        this.advance(TimeOfDay.AT_07_00);

        // Assert
        assertEquals(AgendaBlockPosition.RESOLVED, agenda.positionOf(0));
        assertEquals(AgendaActionStanding.ENDED, agenda.actionStandingAt(0, at(TimeOfDay.AT_07_00)));
        assertSame(expiry, agenda.actionOutcomeOf(0));
    }

    @Test
    void classifiesAWindowStartingExactlyAtBedtimeAsOutsideWakingHours() {
        // Arrange
        GameTicks bedtimeAtTheAnchor = GameTicks.of(Math.toIntExact(at(TimeOfDay.AT_20_30) - at(TimeOfDay.AT_21_00)));
        this.install(bundleWithSleepOffset(bedtimeAtTheAnchor, block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_20_30, FISH)),
                at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();

        // Act
        AgendaActionStanding standing = agenda.actionStandingAt(1, at(TimeOfDay.AT_08_00));

        // Assert
        assertEquals(agenda.windowStartDayTime(1), agenda.windowEndDayTime(1));
        assertEquals(AgendaActionStanding.OUTSIDE_WAKING_HOURS, standing);
    }

    @Test
    void classifiesAWindowHoldingNoWakingHoursAsOutsideWakingHours_atEveryTimeAndAfterItResolves() {
        // Arrange
        this.install(bundleWithSleepOffset(EARLY_BIRD_OFFSET, block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_20_30, FISH)),
                at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        long bedtime = at(TimeOfDay.AT_21_00) + EARLY_BIRD_OFFSET.getTicksAsInt();

        // Act
        AgendaActionStanding beforeResolving = agenda.actionStandingAt(1, at(TimeOfDay.AT_08_00));
        this.advance(bedtime);
        AgendaActionStanding afterResolving = agenda.actionStandingAt(1, bedtime);
        AgendaActionStanding afterResolvingEarlierTime = agenda.actionStandingAt(1, at(TimeOfDay.AT_08_00));

        // Assert
        assertEquals(AgendaActionStanding.OUTSIDE_WAKING_HOURS, beforeResolving);
        assertEquals(AgendaBlockPosition.RESOLVED, agenda.positionOf(1));
        assertEquals(AgendaActionStanding.OUTSIDE_WAKING_HOURS, afterResolving);
        assertEquals(AgendaActionStanding.OUTSIDE_WAKING_HOURS, afterResolvingEarlierTime);
        assertNotNull(agenda.actionOutcomeOf(1));
    }

    @Test
    void classifiesAWindowHoldingNoWakingHoursAsOutsideWakingHours_evenWhenInstallationSkippedIt() {
        // Arrange
        this.install(bundleWithSleepOffset(EARLY_BIRD_OFFSET, block(TimeOfDay.AT_08_00, GIFT), block(TimeOfDay.AT_20_30, FISH)),
                at(TimeOfDay.AT_22_00));
        InstalledAgenda agenda = this.agenda();

        // Act / Assert
        assertEquals(AgendaActionStanding.SKIPPED_AT_INSTALLATION, agenda.actionStandingAt(0, at(TimeOfDay.AT_22_00)));
        assertEquals(AgendaActionStanding.OUTSIDE_WAKING_HOURS, agenda.actionStandingAt(1, at(TimeOfDay.AT_22_00)));
    }

    @Test
    void raisesTheVersion_whenABlockBecomesCurrent_andNotWhenAnAdvanceChangesNothing() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_07_00));
        InstalledAgenda agenda = this.agenda();
        int beforeAnything = agenda.getProgressVersion();

        // Act
        this.advance(at(TimeOfDay.AT_08_00) - 1);
        int afterQuietAdvance = agenda.getProgressVersion();
        this.advance(TimeOfDay.AT_08_00);
        int afterBecomingCurrent = agenda.getProgressVersion();
        this.advance(TimeOfDay.AT_08_00);
        int afterRepeatedAdvance = agenda.getProgressVersion();

        // Assert
        assertEquals(beforeAnything, afterQuietAdvance);
        assertTrue(afterBecomingCurrent > afterQuietAdvance);
        assertEquals(afterBecomingCurrent, afterRepeatedAdvance);
    }

    @Test
    void raisesTheVersion_whenABlockResolves() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        int before = agenda.getProgressVersion();

        // Act
        this.advance(TimeOfDay.AT_22_00);

        // Assert
        assertEquals(AgendaBlockPosition.RESOLVED, agenda.positionOf(0));
        assertTrue(agenda.getProgressVersion() > before);
    }

    @Test
    void raisesTheVersion_whenAnActionStartsAndWhenItEnds_andNotWhenTheStartReportsAgain() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        int beforeStart = agenda.getProgressVersion();

        // Act
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);
        int afterStart = agenda.getProgressVersion();
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME + 5, STARTED_AT);
        int afterRepeatedStart = agenda.getProgressVersion();
        proposal.occurrence().reportAttemptEnded(endedOutcome(proposal, ExecutionEndingReason.COMPLETED), START_GAME_TIME + 10);
        int afterEnd = agenda.getProgressVersion();

        // Assert
        assertTrue(afterStart > beforeStart);
        assertEquals(afterStart, afterRepeatedStart);
        assertTrue(afterEnd > afterStart);
    }

    @Test
    void readsTheActionStartFromTheStartReport_whileTheActionRuns() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        CivilDateTime beforeStartReport = agenda.actionStartedAtOf(0);

        // Act
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);

        // Assert
        assertNull(beforeStartReport);
        assertEquals(STARTED_AT, agenda.actionStartedAtOf(0));
    }

    @Test
    void readsTheActionStartFromTheOutcome_afterTheActionEnds() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        ExecutionOutcome outcome = endedOutcome(proposal, ExecutionEndingReason.COMPLETED);
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);

        // Act
        proposal.occurrence().reportAttemptEnded(outcome, START_GAME_TIME + 100);

        // Assert
        assertNotNull(outcome.startedAt());
        assertNotEquals(STARTED_AT, outcome.startedAt());
        assertEquals(outcome.startedAt(), agenda.actionStartedAtOf(0));
    }

    @Test
    void readsNoActionStart_whenTheActionFailedToStartOrTheBlockHasNoAction() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);

        // Act
        proposal.occurrence().reportAttemptEnded(endedOutcome(proposal, ExecutionEndingReason.PRECONDITIONS_FAILED),
                START_GAME_TIME);

        // Assert
        assertNull(agenda.actionStartedAtOf(0));
        assertNull(agenda.actionStartedAtOf(1));
    }

    @Test
    void keepsTheFirstActionStart_whenTheStartReportsAgain() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), at(TimeOfDay.AT_08_00));
        InstalledAgenda agenda = this.agenda();
        ForegroundActionProposal.Planned proposal = this.nextProposal(TimeOfDay.AT_08_00);
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);

        // Act
        proposal.occurrence().reportAttemptStarted(START_GAME_TIME + 5, new CivilDateTime(at(TimeOfDay.AT_10_00)));

        // Assert
        assertEquals(STARTED_AT, agenda.actionStartedAtOf(0));
    }

    @Test
    void recordsTheActionStartOnlyInTheReplacedAgenda_whenAnOutgoingRunReportsItsStart() {
        // Arrange
        PlanningBundle bundle = bundleOf(block(TimeOfDay.AT_08_00, FISH));
        this.install(bundle, at(TimeOfDay.AT_08_00));
        InstalledAgenda replaced = this.agenda();
        ForegroundActionProposal.Planned outgoing = this.nextProposal(TimeOfDay.AT_08_00);
        this.install(bundle, at(TimeOfDay.AT_08_00));
        InstalledAgenda replacement = this.agenda();

        // Act
        outgoing.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);

        // Assert
        assertEquals(STARTED_AT, replaced.actionStartedAtOf(0));
        assertNull(replacement.actionStartedAtOf(0));
    }

    private InstalledAgenda agenda() {
        InstalledAgenda agenda = this.state.getInstalledAgenda();
        assertNotNull(agenda);
        return agenda;
    }

    private void install(PlanningBundle bundle, long dayTime) {
        this.state.install(bundle, new FixedDurationBehaviorCatalog(), AgendaTestBundles.rhythmOf(bundle),
                AgendaTestBundles.MINIMUM_BREAK, START_GAME_TIME, dayTime);
    }

    private void advance(TimeOfDay dayTime) {
        this.advance(at(dayTime));
    }

    private void advance(long dayTime) {
        this.state.advanceBlocksAndPauses(START_GAME_TIME, dayTime, null, null, false);
    }

    private ForegroundActionProposal.Planned nextProposal(TimeOfDay dayTime) {
        this.advance(dayTime);
        ForegroundActionProposal.Planned proposal = this.state.nextProposal(START_GAME_TIME, at(dayTime), null, null, true);
        assertNotNull(proposal);
        return proposal;
    }

    private static ExecutionOutcome endedOutcome(ForegroundActionProposal.Planned proposal, ExecutionEndingReason reason) {
        CivilDateTime startedAt = reason.impliesActionStarted() ? new CivilDateTime(0) : null;
        EndedAction endedAction = proposal.endedActionAt(reason, startedAt, new CivilDateTime(1), null);
        assertNotNull(endedAction);
        return endedAction.outcome();
    }

    private static BehaviorInvocation behavior(BehaviorKey key) {
        return new BehaviorInvocation(key, "", InvocationArguments.NONE);
    }

    private static AgendaBlock block(TimeOfDay anchor) {
        return blockAt(anchor).build();
    }

    private static AgendaBlock block(TimeOfDay anchor, BehaviorInvocation action) {
        return blockAt(anchor).action(action).build();
    }

}
