package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.EndedForegroundRun;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.StartWindowExpiryCause;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Random;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.blockAt;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.bundleOf;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.bundleWithSleepOffset;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.outcomesOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgendaExecutionStateTest {

    private static final long START_GAME_TIME = 50_000L;
    private static final CivilDateTime STARTED_AT = new CivilDateTime(at(TimeOfDay.AT_08_00));
    private static final boolean REACTIVE_ACTIVITY = true;
    private static final boolean NON_REACTIVE_ACTIVITY = false;
    private static final ClockTicks BREAK = AgendaTestBundles.MINIMUM_BREAK;
    private static final long BREAK_TICKS = BREAK.getTicks();
    // Shifts bedtime to 20:24, before the 20:30 anchor.
    private static final GameTicks EARLY_BIRD_OFFSET = GameTicks.of(-600);
    // Shifts the 07:00 wake to 06:30.
    private static final GameTicks EARLY_RISER_OFFSET = GameTicks.of(-500);

    private static final BehaviorInvocation FISH = behavior(BehaviorKey.FISHING);
    private static final String FISH_REASON = "the pond is stocked";
    private static final BehaviorInvocation REASONED_FISH =
            new BehaviorInvocation(BehaviorKey.FISHING, FISH_REASON, InvocationArguments.NONE);
    private static final BehaviorInvocation GIFT = behavior(BehaviorKey.DONATE_EMERALDS);
    private static final BehaviorInvocation EAT = behavior(BehaviorKey.EAT_FOOD);
    private static final BehaviorInvocation PET = behavior(BehaviorKey.PET_ANIMAL);
    private static final AgendaGapFilling PET_FILLING = new AgendaGapFilling.RepeatSequenceFilling(List.of(PET));

    private final AgendaExecutionState state = new AgendaExecutionState(new Random(1));

    // ---- the block action ----

    @Test
    void proposesTheAction_fromTheMomentTheBlockBecomesCurrent() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        ForegroundActionProposal.Planned atActivation = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);

        // Assert
        assertNotNull(atActivation);
        assertEquals(BehaviorKey.FISHING, atActivation.behaviorKey());
        assertEquals(ExecutionOrigin.PLANNED_BLOCK_ACTION, atActivation.origin());
    }

    @Test
    void proposesTheSameAction_untilItsOccurrenceReportsTheStart() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        ForegroundActionProposal.Planned first = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        ForegroundActionProposal.Planned second = this.next(START_GAME_TIME + 5, TimeOfDay.AT_08_00);

        // Assert
        assertNotNull(first);
        assertSame(first, second);
        assertTrue(this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true));
    }

    @Test
    void proposesNothing_whileARunIsInstalledAfterTheStartReport() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned fishing = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        fishing.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 10_000, at(TimeOfDay.AT_08_00), ExecutionOrigin.PLANNED_BLOCK_ACTION, null,
                NON_REACTIVE_ACTIVITY);
        ForegroundActionProposal.Planned whileRunning = this.state.nextProposal(START_GAME_TIME + 10_000,
                at(TimeOfDay.AT_08_00), ExecutionOrigin.PLANNED_BLOCK_ACTION, null, true);

        // Assert
        assertNull(whileRunning);
        assertFalse(this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true));
    }

    @Test
    void offersTheActionOnlyOnce_andNoFurtherWorkWhenFillingIsAmbient() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        runToCompletion(this.next(START_GAME_TIME, TimeOfDay.AT_08_00), START_GAME_TIME, START_GAME_TIME + 100);

        // Act
        ForegroundActionProposal.Planned later = this.next(START_GAME_TIME + 100_000, TimeOfDay.AT_08_00);

        // Assert
        assertNull(later);
        assertFalse(this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true));
    }

    @Test
    void waitsOutTheBreakAfterTheAction_beforeGapFillingBegins() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        runToCompletion(this.next(START_GAME_TIME, TimeOfDay.AT_08_00), START_GAME_TIME, START_GAME_TIME + 300);
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, START_GAME_TIME + 300);

        // Act
        ForegroundActionProposal.Planned tooEarly = this.next(START_GAME_TIME + 300 + BREAK_TICKS - 1, TimeOfDay.AT_08_00, ended);
        ForegroundActionProposal.Planned onTime = this.next(START_GAME_TIME + 300 + BREAK_TICKS, TimeOfDay.AT_08_00, ended);

        // Assert
        assertNull(tooEarly);
        assertNotNull(onTime);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, onTime.origin());
    }

    @Test
    void countsTheBreakInSimulationTicks_whileDaylightIsFrozen() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long frozenDayTime = at(TimeOfDay.AT_08_00) + 100;
        runToCompletion(this.next(START_GAME_TIME, frozenDayTime), START_GAME_TIME, START_GAME_TIME + 100);
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, START_GAME_TIME + 100);

        // Act
        ForegroundActionProposal.Planned duringBreak =
                this.next(START_GAME_TIME + 100 + BREAK_TICKS - 1, frozenDayTime, ended);
        ForegroundActionProposal.Planned afterBreak = this.next(START_GAME_TIME + 100 + BREAK_TICKS, frozenDayTime, ended);

        // Assert
        assertNull(duringBreak);
        assertNotNull(afterBreak);
        assertEquals(BehaviorKey.PET_ANIMAL, afterBreak.behaviorKey());
    }

    @Test
    void keepsTheBlockCurrentAndExpiresNothing_whileDaylightIsFrozen() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        ForegroundActionProposal.Planned early = this.next(START_GAME_TIME + 60_000, TimeOfDay.AT_08_00);
        ForegroundActionProposal.Planned muchLater = this.next(START_GAME_TIME + 1_000_000, TimeOfDay.AT_08_00);

        // Assert
        assertNotNull(early);
        assertSame(early, muchLater);
        assertTrue(this.state.takeExpiredActions().isEmpty());
    }

    // ---- failed starts and interruptions ----

    @Test
    void pausesSelectionForOneBreak_afterAFailedStartAndNeverRetriesTheAction() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned fishing = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        fishing.occurrence().reportAttemptEnded(endedOutcome(fishing, ExecutionEndingReason.PRECONDITIONS_FAILED), START_GAME_TIME);

        // Act
        ForegroundActionProposal.Planned tooEarly = this.next(START_GAME_TIME + BREAK_TICKS - 1, TimeOfDay.AT_08_00);
        ForegroundActionProposal.Planned onTime = this.next(START_GAME_TIME + BREAK_TICKS, TimeOfDay.AT_08_00);

        // Assert
        assertNull(tooEarly);
        assertNotNull(onTime);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, onTime.origin());
        assertFalse(this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true));
    }

    @Test
    void stampsTheSelectionPauseFromTheReportedGameTime_notTheProposalTime() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned fishing = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        long reportedAt = START_GAME_TIME + 50;
        fishing.occurrence().reportAttemptEnded(endedOutcome(fishing, ExecutionEndingReason.EXCEPTION_BEFORE_START), reportedAt);

        // Act
        ForegroundActionProposal.Planned beforeReportedPauseEnds = this.next(reportedAt + BREAK_TICKS - 1, TimeOfDay.AT_08_00);
        ForegroundActionProposal.Planned afterReportedPauseEnds = this.next(reportedAt + BREAK_TICKS, TimeOfDay.AT_08_00);

        // Assert
        assertNull(beforeReportedPauseEnds);
        assertNotNull(afterReportedPauseEnds);
    }

    @Test
    void keepsTheFirstSelectionPause_whenAFailedStartReportsTwice() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned fishing = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        ExecutionOutcome failure = endedOutcome(fishing, ExecutionEndingReason.PRECONDITIONS_FAILED);
        fishing.occurrence().reportAttemptEnded(failure, START_GAME_TIME);

        // Act
        fishing.occurrence().reportAttemptEnded(failure, START_GAME_TIME + 50);

        // Assert
        assertNotNull(this.next(START_GAME_TIME + BREAK_TICKS, TimeOfDay.AT_08_00));
    }

    @Test
    void neverResumesAnInterruptedAction() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned fishing = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        fishing.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);
        fishing.occurrence().reportAttemptEnded(endedOutcome(fishing, ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION),
                START_GAME_TIME + 100);
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, START_GAME_TIME + 100);

        // Act
        ForegroundActionProposal.Planned next = this.next(START_GAME_TIME + 100 + BREAK_TICKS, TimeOfDay.AT_08_00, ended);

        // Assert
        assertNotNull(next);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, next.origin());
        assertFalse(this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true));
    }

    @Test
    void doesNotRestartTheBreak_whenNoRunEndedSinceTheLastOne() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, GIFT)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long situationalStart = START_GAME_TIME + 10;
        long situationalEnd = START_GAME_TIME + 50;
        EndedForegroundRun ended = ended(ExecutionOrigin.SITUATIONAL, situationalStart, situationalEnd);

        // Act
        boolean proposedDuringBreak = false;
        for (long probeTime = situationalEnd + 1; probeTime < situationalEnd + BREAK_TICKS; probeTime += 20) {
            proposedDuringBreak |= this.next(probeTime, TimeOfDay.AT_08_00, ended) != null;
        }
        ForegroundActionProposal.Planned onTime = this.next(situationalEnd + BREAK_TICKS, TimeOfDay.AT_08_00, ended);

        // Assert
        assertFalse(proposedDuringBreak);
        assertNotNull(onTime);
    }

    // ---- whether the action is due ----

    @Test
    void makesTheActionDue_fromActivationAndNotBefore() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_07_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 699, at(TimeOfDay.AT_08_00) - 1, null, null, false);
        boolean justBeforeAnchor = this.state.isBlockActionDue(at(TimeOfDay.AT_08_00) - 1, true);
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 700, at(TimeOfDay.AT_08_00), null, null, false);
        boolean atAnchor = this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true);

        // Assert
        assertFalse(justBeforeAnchor);
        assertTrue(atAnchor);
    }

    @Test
    void makesNoActionDue_whileTheActivityExcludesPlannedWork() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 10, at(TimeOfDay.AT_08_00), null, null, true);

        // Act
        boolean whileExcluded = this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), false);
        boolean whileAdmitted = this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true);

        // Assert
        assertFalse(whileExcluded);
        assertTrue(whileAdmitted);
    }

    @Test
    void keepsTheActionDue_throughTheBreakAfterASituationalRun() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long situationalEnd = START_GAME_TIME + 50;
        EndedForegroundRun ended = ended(ExecutionOrigin.SITUATIONAL, START_GAME_TIME + 10, situationalEnd);

        // Act
        ForegroundActionProposal.Planned duringBreak = this.next(situationalEnd + 10, TimeOfDay.AT_08_00, ended);
        this.state.advanceBlocksAndPauses(situationalEnd + 10, at(TimeOfDay.AT_08_00), null, ended, false);

        // Assert
        assertNull(duringBreak);
        assertTrue(this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true));
    }

    @Test
    void makesNoActionDue_forABlockWithoutAnAction() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act, Assert
        assertFalse(this.state.isBlockActionDue(at(TimeOfDay.AT_08_00), true));
    }

    // ---- start-window expiry of the current block ----

    @Test
    void expiresTheUnstartedActionWithItsOutcomeDetails_whenTheBlockStopsBeingCurrent() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_10_00) + 7, null, null, false);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(1, expired.size());
        ExecutionOutcome outcome = expired.getFirst();
        assertEquals(BehaviorKey.FISHING, outcome.behaviorKey());
        assertEquals(ExecutionOrigin.PLANNED_BLOCK_ACTION, outcome.origin());
        assertEquals(ExecutionEndingReason.START_WINDOW_EXPIRED, outcome.endingReason());
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_10_00) + 7), outcome.endedAt());
        assertNull(outcome.startedAt());
    }

    @Test
    void reportsNothing_forABlockWithoutAnAction() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, null, PET_FILLING), block(TimeOfDay.AT_10_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_10_00), null, null, false);
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 1_800, at(TimeOfDay.AT_21_00), null, null, false);

        // Assert
        assertTrue(this.state.takeExpiredActions().isEmpty());
    }

    @Test
    void reportsOneOutcomePerUnstartedAction_acrossAllResolvedBlocks() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT), block(TimeOfDay.AT_12_00, EAT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_21_00), null, null, false);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(List.of(BehaviorKey.FISHING, BehaviorKey.DONATE_EMERALDS, BehaviorKey.EAT_FOOD),
                expired.stream().map(ExecutionOutcome::behaviorKey).toList());
    }

    @Test
    void takeExpiredActions_forgetsWhatItReturned() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_10_00), null, null, false);

        // Act
        List<ExecutionOutcome> first = outcomesOf(this.state.takeExpiredActions());
        List<ExecutionOutcome> second = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(1, first.size());
        assertTrue(second.isEmpty());
    }

    @Test
    void expiresWithActivityExcludedPlannedWork_whenTheActivityIsReactive_evenWhenARunIsInstalled() {
        // Arrange
        this.installBlockWithGiftThenAnEmptyBlock();

        // Act
        StartWindowExpiryCause cause = this.expireGiftWith(ExecutionOrigin.SITUATIONAL, null, REACTIVE_ACTIVITY);

        // Assert
        assertEquals(StartWindowExpiryCause.ACTIVITY_EXCLUDED_PLANNED_WORK, cause);
    }

    @Test
    void expiresWithEarlierPlannedWork_whenAPlannedRunIsInstalled() {
        // Arrange
        this.installBlockWithGiftThenAnEmptyBlock();

        // Act
        StartWindowExpiryCause cause = this.expireGiftWith(ExecutionOrigin.PLANNED_BLOCK_ACTION, null, NON_REACTIVE_ACTIVITY);

        // Assert
        assertEquals(StartWindowExpiryCause.EARLIER_PLANNED_WORK, cause);
    }

    @Test
    void expiresWithAnotherAdmittedAction_whenASituationalRunIsInstalled() {
        // Arrange
        this.installBlockWithGiftThenAnEmptyBlock();

        // Act
        StartWindowExpiryCause cause = this.expireGiftWith(ExecutionOrigin.SITUATIONAL, null, NON_REACTIVE_ACTIVITY);

        // Assert
        assertEquals(StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION, cause);
    }

    @Test
    void expiresWithAnotherAdmittedAction_whenTheBreakAfterASituationalRunHolds() {
        // Arrange
        this.installBlockWithGiftThenAnEmptyBlock();
        long expiryGameTime = START_GAME_TIME + 900;
        EndedForegroundRun ended = ended(ExecutionOrigin.SITUATIONAL, START_GAME_TIME + 10, expiryGameTime - 5);

        // Act
        StartWindowExpiryCause cause = this.expireGiftWith(null, ended, NON_REACTIVE_ACTIVITY);

        // Assert
        assertEquals(StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION, cause);
    }

    @Test
    void expiresWithEarlierPlannedWork_whenTheBreakAfterAPlannedRunHolds() {
        // Arrange
        this.installBlockWithGiftThenAnEmptyBlock();
        long expiryGameTime = START_GAME_TIME + 900;
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME + 10, expiryGameTime - 5);

        // Act
        StartWindowExpiryCause cause = this.expireGiftWith(null, ended, NON_REACTIVE_ACTIVITY);

        // Assert
        assertEquals(StartWindowExpiryCause.EARLIER_PLANNED_WORK, cause);
    }

    @Test
    void expiresWithEarlierPlannedWork_whenNothingIdentifiesABlocker() {
        // Arrange
        this.installBlockWithGiftThenAnEmptyBlock();

        // Act
        StartWindowExpiryCause cause = this.expireGiftWith(null, null, NON_REACTIVE_ACTIVITY);

        // Assert
        assertEquals(StartWindowExpiryCause.EARLIER_PLANNED_WORK, cause);
    }

    @Test
    void doesNotExpireARunningAction_andLetsItsLaterReportChangeNothingInTheNextBlock() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, EAT, PET_FILLING)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned fishing = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        fishing.occurrence().reportAttemptStarted(START_GAME_TIME, STARTED_AT);
        long anchorGameTime = START_GAME_TIME + 1_000;

        // Act
        this.state.advanceBlocksAndPauses(anchorGameTime, at(TimeOfDay.AT_10_00), ExecutionOrigin.PLANNED_BLOCK_ACTION, null, false);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());
        long fishingEnd = anchorGameTime + 100;
        fishing.occurrence().reportAttemptEnded(endedOutcome(fishing, ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED), fishingEnd);
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, fishingEnd);
        ForegroundActionProposal.Planned afterwards = this.next(fishingEnd, TimeOfDay.AT_10_00, ended);

        // Assert
        assertTrue(expired.isEmpty());
        assertNotNull(afterwards);
        assertEquals(BehaviorKey.EAT_FOOD, afterwards.behaviorKey());
        assertTrue(this.state.takeExpiredActions().isEmpty());
    }

    @Test
    void neverProposesAnExpiredAction() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, GIFT), block(TimeOfDay.AT_10_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_10_00), null, null, false);

        // Act
        ForegroundActionProposal.Planned later = this.next(START_GAME_TIME + 1_000_000, TimeOfDay.AT_10_00);

        // Assert
        assertNull(later);
    }

    // ---- blocks that never become current ----

    @Test
    void reportsOutsideWakingWindow_forABlockEndingBeforeTheWake() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_05_00, FISH), block(TimeOfDay.AT_06_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_04_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 10, at(TimeOfDay.AT_06_00), null, null, false);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(1, expired.size());
        assertEquals(BehaviorKey.FISHING, expired.getFirst().behaviorKey());
        assertEquals(StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW, expired.getFirst().startWindowExpiryCause());
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_06_00)), expired.getFirst().endedAt());
    }

    @Test
    void reportsOutsideWakingWindow_atTheBedtimeForBlocksAnchoredAtOrAfterIt_notAtTheirAnchors() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_21_00, FISH), block(TimeOfDay.AT_22_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 5, at(TimeOfDay.AT_21_00) - 1, null, null, false);
        List<ExecutionOutcome> justBeforeBedtime = outcomesOf(this.state.takeExpiredActions());
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 10, at(TimeOfDay.AT_21_00), null, null, false);
        List<ExecutionOutcome> atBedtime = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertTrue(justBeforeBedtime.isEmpty());
        assertEquals(List.of(BehaviorKey.FISHING, BehaviorKey.DONATE_EMERALDS),
                atBedtime.stream().map(ExecutionOutcome::behaviorKey).toList());
        for (ExecutionOutcome outcome : atBedtime) {
            assertEquals(StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW, outcome.startWindowExpiryCause());
            assertEquals(new CivilDateTime(at(TimeOfDay.AT_21_00)), outcome.endedAt());
        }
    }

    @Test
    void reportsOutsideWakingWindow_atAnEarlyExactBedtime_forABlockAnchoredAfterIt() {
        // Arrange
        this.install(bundleWithSleepOffset(EARLY_BIRD_OFFSET, block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_20_30, FISH)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long exactBedtime = at(TimeOfDay.AT_21_00) + EARLY_BIRD_OFFSET.getTicksAsInt();

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 5, exactBedtime - 1, null, null, false);
        List<ExecutionOutcome> justBeforeBedtime = outcomesOf(this.state.takeExpiredActions());
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 10, exactBedtime, null, null, false);
        List<ExecutionOutcome> atBedtime = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertTrue(justBeforeBedtime.isEmpty());
        assertEquals(1, atBedtime.size());
        assertEquals(StartWindowExpiryCause.OUTSIDE_WAKING_WINDOW, atBedtime.getFirst().startWindowExpiryCause());
    }

    @Test
    void reportsClockAdvancedPastBlock_whenTheClockJumpsOverABlockInsideTheWakingWindow() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_07_00));

        // Act
        ForegroundActionProposal.Planned afterJump = this.next(START_GAME_TIME + 10, TimeOfDay.AT_11_00);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(1, expired.size());
        assertEquals(BehaviorKey.FISHING, expired.getFirst().behaviorKey());
        assertEquals(StartWindowExpiryCause.CLOCK_ADVANCED_PAST_BLOCK, expired.getFirst().startWindowExpiryCause());
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_11_00)), expired.getFirst().endedAt());
        assertNotNull(afterJump);
        assertEquals(BehaviorKey.DONATE_EMERALDS, afterJump.behaviorKey());
    }

    @Test
    void skipsBlocksOverAtInstallWithoutOutcomes_andStartsTheCurrentBlockFromItsTop() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_11_00));

        // Act
        ForegroundActionProposal.Planned first = this.next(START_GAME_TIME, TimeOfDay.AT_11_00);
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 5_000, at(TimeOfDay.AT_21_00), null, null, false);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertNotNull(first);
        assertEquals(BehaviorKey.DONATE_EMERALDS, first.behaviorKey());
        assertEquals(List.of(BehaviorKey.DONATE_EMERALDS), expired.stream().map(ExecutionOutcome::behaviorKey).toList());
    }

    @Test
    void skipsBlocksAnchoredAfterTheBedtimeAtInstall_whenInstalledAtTheBedtime() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_22_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_21_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 5_000, at(TimeOfDay.AT_22_00), null, null, false);

        // Assert
        assertTrue(this.state.takeExpiredActions().isEmpty());
    }

    @Test
    void makesABlockCurrentExactlyAtItsAnchor() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_07_00));

        // Act
        ForegroundActionProposal.Planned justBefore = this.next(START_GAME_TIME, at(TimeOfDay.AT_08_00) - 1);
        ForegroundActionProposal.Planned atAnchor = this.next(START_GAME_TIME + 1, at(TimeOfDay.AT_08_00));

        // Assert
        assertNull(justBefore);
        assertNotNull(atAnchor);
    }

    @Test
    void makesABlockAnchoredBeforeTheWakeCurrentAtTheWake() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_06_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_05_00));

        // Act
        ForegroundActionProposal.Planned beforeWake = this.next(START_GAME_TIME, at(TimeOfDay.AT_07_00) - 1);
        ForegroundActionProposal.Planned atWake = this.next(START_GAME_TIME + 1, at(TimeOfDay.AT_07_00));
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertNull(beforeWake);
        assertNotNull(atWake);
        assertEquals(BehaviorKey.FISHING, atWake.behaviorKey());
        assertTrue(expired.isEmpty());
    }

    @Test
    void proposesNothingAfterBedtime_andExpiresTheLastBlock() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_20_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_20_00));

        // Act
        ForegroundActionProposal.Planned atBedtime = this.next(START_GAME_TIME + 100, TimeOfDay.AT_21_00);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertNull(atBedtime);
        assertEquals(1, expired.size());
    }

    // ---- activation ----

    @Test
    void handsOverWithoutABreak_whenARunInstalledAtActivationEndsLater() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long anchorGameTime = START_GAME_TIME + 2_000;
        this.state.advanceBlocksAndPauses(anchorGameTime, at(TimeOfDay.AT_10_00), ExecutionOrigin.PLANNED_BLOCK_ACTION, null, false);
        long runEnd = anchorGameTime + 100;
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, runEnd);

        // Act
        ForegroundActionProposal.Planned handover = this.next(runEnd, TimeOfDay.AT_10_00, ended);

        // Assert
        assertNotNull(handover);
        assertEquals(BehaviorKey.DONATE_EMERALDS, handover.behaviorKey());
    }

    @Test
    void appliesTheBreak_afterARunThatStartedSinceActivation() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long anchorGameTime = START_GAME_TIME + 2_000;
        this.state.advanceBlocksAndPauses(anchorGameTime, at(TimeOfDay.AT_10_00), null, null, false);
        long runEnd = anchorGameTime + 100;
        EndedForegroundRun ended = ended(ExecutionOrigin.SITUATIONAL, anchorGameTime + 10, runEnd);

        // Act
        ForegroundActionProposal.Planned duringBreak = this.next(runEnd + BREAK_TICKS - 1, TimeOfDay.AT_10_00, ended);
        ForegroundActionProposal.Planned afterBreak = this.next(runEnd + BREAK_TICKS, TimeOfDay.AT_10_00, ended);

        // Assert
        assertNull(duringBreak);
        assertNotNull(afterBreak);
    }

    @Test
    void appliesTheBreak_afterARunThatStartedExactlyOnTheActivationTick() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, GIFT)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long runEnd = START_GAME_TIME + 100;
        EndedForegroundRun ended = ended(ExecutionOrigin.SITUATIONAL, START_GAME_TIME, runEnd);

        // Act
        ForegroundActionProposal.Planned duringBreak = this.next(runEnd + BREAK_TICKS - 1, TimeOfDay.AT_08_00, ended);
        ForegroundActionProposal.Planned afterBreak = this.next(runEnd + BREAK_TICKS, TimeOfDay.AT_08_00, ended);

        // Assert
        assertNull(duringBreak);
        assertNotNull(afterBreak);
    }

    @Test
    void endsTheBreakOfAnEarlierBlockAtTheNextAnchor() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long fishingEnd = START_GAME_TIME + 1_000;
        runToCompletion(this.next(START_GAME_TIME, TimeOfDay.AT_08_00), START_GAME_TIME, fishingEnd);
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, fishingEnd);

        // Act
        ForegroundActionProposal.Planned atAnchor = this.next(fishingEnd + 1, TimeOfDay.AT_10_00, ended);

        // Assert
        assertNotNull(atAnchor);
        assertEquals(BehaviorKey.DONATE_EMERALDS, atAnchor.behaviorKey());
    }

    @Test
    void endsTheSelectionPauseOfAnEarlierBlockAtTheNextAnchor() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned fishing = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        long failedAt = START_GAME_TIME + 1_000;
        fishing.occurrence().reportAttemptEnded(endedOutcome(fishing, ExecutionEndingReason.PRECONDITIONS_FAILED), failedAt);

        // Act
        ForegroundActionProposal.Planned atAnchor = this.next(failedAt + 1, TimeOfDay.AT_10_00);

        // Assert
        assertNotNull(atAnchor);
        assertEquals(BehaviorKey.DONATE_EMERALDS, atAnchor.behaviorKey());
    }

    // ---- replacement ----

    @Test
    void ignoresAReportFromAnOccurrenceOfAReplacedAgenda() {
        // Arrange
        PlanningBundle bundle = bundleOf(block(TimeOfDay.AT_08_00, FISH));
        this.install(bundle, START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned oldProposal = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        this.install(bundle, START_GAME_TIME + 10, at(TimeOfDay.AT_08_00));

        // Act
        oldProposal.occurrence().reportAttemptEnded(endedOutcome(oldProposal, ExecutionEndingReason.PRECONDITIONS_FAILED), START_GAME_TIME + 20);
        ForegroundActionProposal.Planned replacement = this.next(START_GAME_TIME + 30, TimeOfDay.AT_08_00);

        // Assert
        assertNotNull(replacement);
        assertEquals(BehaviorKey.FISHING, replacement.behaviorKey());
        assertNotSame(oldProposal.occurrence(), replacement.occurrence());
    }

    // ---- the civil clock moving backward ----

    @Test
    void proposesNoAction_whileTheClockSitsBeforeTheCurrentBlockAnchor() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_10_00));

        // Act
        ForegroundActionProposal.Planned beforeAnchor = this.next(START_GAME_TIME + 1, at(TimeOfDay.AT_10_00) - 1);
        ForegroundActionProposal.Planned muchEarlier = this.next(START_GAME_TIME + 2, TimeOfDay.AT_08_00);

        // Assert
        assertNull(beforeAnchor);
        assertNull(muchEarlier);
    }

    @Test
    void proposesNoFiller_whileTheClockSitsBeforeTheCurrentBlockAnchor() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_10_00, null, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_10_00));

        // Act
        ForegroundActionProposal.Planned beforeAnchor = this.next(START_GAME_TIME + 1, at(TimeOfDay.AT_10_00) - 1);
        ForegroundActionProposal.Planned atAnchor = this.next(START_GAME_TIME + 2, TimeOfDay.AT_10_00);

        // Assert
        assertNull(beforeAnchor);
        assertNotNull(atAnchor);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, atAnchor.origin());
    }

    @Test
    void holdsNothingBack_whileTheClockSitsBeforeTheCurrentBlockAnchor() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_10_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_10_00));

        // Act
        boolean beforeAnchor = this.state.isBlockActionDue(at(TimeOfDay.AT_10_00) - 1, true);
        boolean atAnchor = this.state.isBlockActionDue(at(TimeOfDay.AT_10_00), true);

        // Assert
        assertFalse(beforeAnchor);
        assertTrue(atAnchor);
    }

    @Test
    void holdsNothingBack_whenTheClockSitsBeforeTheWakeOfABlockAnchoredBeforeIt() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_06_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_07_00));

        // Act
        boolean beforeWake = this.state.isBlockActionDue(at(TimeOfDay.AT_07_00) - 1, true);
        boolean atWake = this.state.isBlockActionDue(at(TimeOfDay.AT_07_00), true);

        // Assert
        assertFalse(beforeWake);
        assertTrue(atWake);
    }

    @Test
    void offersThePendingActionAgain_whenTheClockReturnsToTheWindow() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_10_00, GIFT)), START_GAME_TIME, at(TimeOfDay.AT_10_00));
        ForegroundActionProposal.Planned original = this.next(START_GAME_TIME, TimeOfDay.AT_10_00);
        this.next(START_GAME_TIME + 10, TimeOfDay.AT_08_00);

        // Act
        ForegroundActionProposal.Planned afterReturn = this.next(START_GAME_TIME + 20, TimeOfDay.AT_10_00);

        // Assert
        assertSame(original, afterReturn);
    }

    @Test
    void continuesFromWhereTheBlockWas_whenTheClockReturnsAfterTheActionFinished() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_10_00, FISH, PET_FILLING)), START_GAME_TIME, at(TimeOfDay.AT_10_00));
        runToCompletion(this.next(START_GAME_TIME, TimeOfDay.AT_10_00), START_GAME_TIME, START_GAME_TIME + 100);
        EndedForegroundRun ended = ended(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, START_GAME_TIME + 100);
        long afterBreak = START_GAME_TIME + 100 + BREAK_TICKS + 50;

        // Act
        ForegroundActionProposal.Planned whileRewound = this.next(afterBreak, TimeOfDay.AT_08_00, ended);
        ForegroundActionProposal.Planned afterReturn = this.next(afterBreak + 1, TimeOfDay.AT_10_00, ended);

        // Assert
        assertNull(whileRewound);
        assertNotNull(afterReturn);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, afterReturn.origin());
        assertTrue(this.state.takeExpiredActions().isEmpty());
    }

    @Test
    void changesNothing_whenTheClockMovesBackInsideTheCurrentBlockWindow() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_12_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned original = this.next(START_GAME_TIME, TimeOfDay.AT_10_00);

        // Act
        ForegroundActionProposal.Planned afterMovingBack = this.next(START_GAME_TIME + 10, at(TimeOfDay.AT_08_00) + 1);
        boolean due = this.state.isBlockActionDue(at(TimeOfDay.AT_08_00) + 1, true);

        // Assert
        assertSame(original, afterMovingBack);
        assertTrue(due);
        assertTrue(this.state.takeExpiredActions().isEmpty());
    }

    @Test
    void neitherReactivatesAnEarlierBlockNorReexpiresItsAction_whenTheClockMovesBackBeforeIt() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        this.next(START_GAME_TIME + 1_000, TimeOfDay.AT_10_00);
        List<ExecutionOutcome> expiredBefore = outcomesOf(this.state.takeExpiredActions());

        // Act
        ForegroundActionProposal.Planned whileRewound = this.next(START_GAME_TIME + 2_000, TimeOfDay.AT_08_00);
        ForegroundActionProposal.Planned afterReturn = this.next(START_GAME_TIME + 3_000, TimeOfDay.AT_10_00);
        List<ExecutionOutcome> expiredAfter = outcomesOf(this.state.takeExpiredActions());

        // Assert
        assertEquals(List.of(BehaviorKey.FISHING), expiredBefore.stream().map(ExecutionOutcome::behaviorKey).toList());
        assertNull(whileRewound);
        assertNotNull(afterReturn);
        assertEquals(BehaviorKey.DONATE_EMERALDS, afterReturn.behaviorKey());
        assertTrue(expiredAfter.isEmpty());
    }

    // ---- dated limits ----

    @Test
    void ordinaryRunCap_isTheCapAtTheFirstAnchorAfterTheStart() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_10_00, 30), block(TimeOfDay.AT_14_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long thirtyCivilMinutes = 500;

        // Act
        CivilDateTime cap = this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_09_00));

        // Assert
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_10_00) + thirtyCivilMinutes), cap);
    }

    @Test
    void ordinaryRunCap_usesTheFollowingAnchor_whenTheRunStartsExactlyOnAnAnchor() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_10_00), block(TimeOfDay.AT_14_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        CivilDateTime cap = this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_10_00));

        // Assert
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_14_00)), cap);
    }

    @Test
    void ordinaryRunCap_isTheExactBedtime_whenNoAnchorFollowsAndTheStartIsBeforeIt() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        CivilDateTime cap = this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_20_00));

        // Assert
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_21_00)), cap);
    }

    @Test
    void ordinaryRunCap_isAbsent_whenTheRunStartsAtOrAfterBedtimeWithNoAnchorFollowing() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act, Assert
        assertNull(this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_21_00)));
        assertNull(this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_22_00)));
    }

    @Test
    void ordinaryRunCap_isAbsent_whenTheRunStartsAtOrAfterAnEarlyBedtimeWithAnAnchorStillFollowing() {
        // Arrange
        this.install(bundleWithSleepOffset(EARLY_BIRD_OFFSET, block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_20_30, 30)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long exactBedtime = at(TimeOfDay.AT_21_00) + EARLY_BIRD_OFFSET.getTicksAsInt();

        // Act, Assert
        assertNull(this.state.ordinaryRunCapStartingAt(exactBedtime));
        assertNull(this.state.ordinaryRunCapStartingAt(exactBedtime + 50));
    }

    @Test
    void ordinaryRunCap_isTheExactBedtime_whenTheFollowingAnchorFallsAfterAnEarlyBedtime() {
        // Arrange
        this.install(bundleWithSleepOffset(EARLY_BIRD_OFFSET, block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_20_30, 30)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long exactBedtime = at(TimeOfDay.AT_21_00) + EARLY_BIRD_OFFSET.getTicksAsInt();

        // Act
        CivilDateTime cap = this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_20_00));

        // Assert
        assertEquals(new CivilDateTime(exactBedtime), cap);
    }

    @Test
    void ordinaryRunCap_isNotBeforeTheWake_whenTheFirstBlockIsAnchoredBeforeTheWake() {
        // Arrange — the 06:00 block is strict, so its anchor cap alone would fall before the 06:30 wake
        this.install(bundleWithSleepOffset(EARLY_RISER_OFFSET, block(TimeOfDay.AT_06_00), block(TimeOfDay.AT_10_00)),
                START_GAME_TIME, at(TimeOfDay.AT_05_30));

        // Act
        CivilDateTime cap = this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_06_00) - 100);

        // Assert
        assertEquals(new CivilDateTime(exactWake(EARLY_RISER_OFFSET)), cap);
    }

    @Test
    void ordinaryRunCap_ignoresABlockResolvedAheadOfTheClock_afterASameDayRewind() {
        // Arrange — the clock ran to 14:00 and was then set back, so the 10:00 and 12:00 blocks are resolved
        this.install(bundleOf(block(TimeOfDay.AT_10_00), block(TimeOfDay.AT_12_00), block(TimeOfDay.AT_14_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        this.advanceTo(TimeOfDay.AT_10_00);
        this.advanceTo(TimeOfDay.AT_12_00);
        this.advanceTo(TimeOfDay.AT_14_00);

        // Act
        CivilDateTime cap = this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_09_00));

        // Assert
        assertEquals(new CivilDateTime(at(TimeOfDay.AT_14_00)), cap);
    }

    @Test
    void ordinaryRunCap_isAbsent_whenNoAgendaIsInstalled() {
        // Act, Assert
        assertNull(this.state.ordinaryRunCapStartingAt(at(TimeOfDay.AT_08_00)));
    }

    // ---- fit ----

    @Test
    void fitsBeforeNextLimit_isTrueForAnyEstimate_whenNoAgendaIsInstalled() {
        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_08_00), Integer.MAX_VALUE));
    }

    @Test
    void fitsBeforeNextLimit_allowsWorkEndingExactlyAtTheNextAnchor_andRefusesOneTickMore() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_10_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long untilAnchor = at(TimeOfDay.AT_10_00) - at(TimeOfDay.AT_09_00);

        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_09_00), untilAnchor));
        assertFalse(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_09_00), untilAnchor + 1));
    }

    @Test
    void fitsBeforeNextLimit_doesNotCountTheNextAnchorsLateness() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_10_00, 30)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long untilAnchor = at(TimeOfDay.AT_10_00) - at(TimeOfDay.AT_09_00);

        // Act, Assert
        assertFalse(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_09_00), untilAnchor + 1));
    }

    @Test
    void fitsBeforeNextLimit_usesTheFirstAnchorStrictlyAfterTheMoment() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_10_00), block(TimeOfDay.AT_14_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long untilNextAnchor = at(TimeOfDay.AT_14_00) - at(TimeOfDay.AT_10_00);

        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_10_00), untilNextAnchor));
        assertFalse(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_10_00), untilNextAnchor + 1));
    }

    @Test
    void fitsBeforeNextLimit_usesTheExactBedtime_whenNoAnchorFollows() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long untilBedtime = at(TimeOfDay.AT_21_00) - at(TimeOfDay.AT_20_00);

        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_20_00), untilBedtime));
        assertFalse(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_20_00), untilBedtime + 1));
    }

    @Test
    void fitsBeforeNextLimit_usesTheEarlierOfTheNextAnchorAndAnEarlyBedtime() {
        // Arrange
        this.install(bundleWithSleepOffset(EARLY_BIRD_OFFSET, block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_20_30, 30)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long exactBedtime = at(TimeOfDay.AT_21_00) + EARLY_BIRD_OFFSET.getTicksAsInt();
        long untilBedtime = exactBedtime - at(TimeOfDay.AT_20_00);

        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_20_00), untilBedtime));
        assertFalse(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_20_00), untilBedtime + 1));
    }

    @Test
    void fitsBeforeNextLimit_usesTheWakeNotTheEarlierAnchor_whenTheFirstBlockIsAnchoredBeforeTheWake() {
        // Arrange
        this.install(bundleWithSleepOffset(EARLY_RISER_OFFSET, block(TimeOfDay.AT_06_00), block(TimeOfDay.AT_10_00)),
                START_GAME_TIME, at(TimeOfDay.AT_05_30));
        long beforeWake = at(TimeOfDay.AT_06_00) - 100;
        long untilWake = exactWake(EARLY_RISER_OFFSET) - beforeWake;

        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(beforeWake, untilWake));
        assertFalse(this.state.fitsBeforeNextLimit(beforeWake, untilWake + 1));
    }

    @Test
    void fitsBeforeNextLimit_ignoresABlockResolvedAheadOfTheClock_afterASameDayRewind() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_10_00), block(TimeOfDay.AT_12_00), block(TimeOfDay.AT_14_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        this.advanceTo(TimeOfDay.AT_10_00);
        this.advanceTo(TimeOfDay.AT_12_00);
        this.advanceTo(TimeOfDay.AT_14_00);
        long untilCurrentBlock = at(TimeOfDay.AT_14_00) - at(TimeOfDay.AT_09_00);

        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_09_00), untilCurrentBlock));
        assertFalse(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_09_00), untilCurrentBlock + 1));
    }

    @Test
    void fitsBeforeNextLimit_isTrueForAnyEstimate_atOrAfterTheExactBedtime() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00), block(TimeOfDay.AT_22_00)), START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act, Assert
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_21_00), Integer.MAX_VALUE));
        assertTrue(this.state.fitsBeforeNextLimit(at(TimeOfDay.AT_21_00) + 100, Integer.MAX_VALUE));
    }

    // ---- the end of the day ----

    @Test
    void hasAdvancedToBedtime_isFalse_whenNoAgendaIsInstalled() {
        // Act, Assert
        assertFalse(this.state.hasAdvancedToBedtime());
    }

    @Test
    void hasAdvancedToBedtime_holdsOnlyOnceTheAdvanceReachesTheExactBedtime() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH), block(TimeOfDay.AT_20_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
        long bedtime = at(TimeOfDay.AT_21_00);

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME, bedtime - 1, null, null, NON_REACTIVE_ACTIVITY);
        boolean beforeBedtime = this.state.hasAdvancedToBedtime();
        this.state.advanceBlocksAndPauses(START_GAME_TIME, bedtime, null, null, NON_REACTIVE_ACTIVITY);

        // Assert
        assertFalse(beforeBedtime);
        assertTrue(this.state.hasAdvancedToBedtime());
    }

    @Test
    void hasAdvancedToBedtime_holdsForAnAgendaWithNoBlocks() {
        // Arrange
        this.install(bundleOf(), START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME, at(TimeOfDay.AT_21_00), null, null, NON_REACTIVE_ACTIVITY);

        // Assert
        assertTrue(this.state.hasAdvancedToBedtime());
    }

    @Test
    void hasAdvancedToBedtime_isClearedByAFreshInstallation() {
        // Arrange
        PlanningBundle bundle = bundleOf(block(TimeOfDay.AT_08_00));
        this.install(bundle, START_GAME_TIME, at(TimeOfDay.AT_08_00));
        this.state.advanceBlocksAndPauses(START_GAME_TIME, at(TimeOfDay.AT_21_00), null, null, NON_REACTIVE_ACTIVITY);

        // Act
        this.install(bundle, START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Assert
        assertFalse(this.state.hasAdvancedToBedtime());
    }

    // ---- ended action facts ----

    @Test
    void queuesTheBlockActionsReasonAndTheInstallationSerial_whenTheCurrentBlockExpires() {
        // Arrange
        // An earlier installation keeps the serial under test apart from the first serial ever issued
        this.install(bundleOf(block(TimeOfDay.AT_08_00)), START_GAME_TIME, at(TimeOfDay.AT_07_00));
        this.install(bundleOf(block(TimeOfDay.AT_08_00, REASONED_FISH), block(TimeOfDay.AT_10_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_10_00), null, null, false);
        List<EndedAction> expired = this.state.takeExpiredActions();

        // Assert
        assertEquals(1, expired.size());
        assertEquals(FISH_REASON, expired.getFirst().reason());
        assertEquals(this.installedSerial(), expired.getFirst().installationSerial());
        assertNull(expired.getFirst().recipient());
    }

    @Test
    void queuesTheBlockActionsReasonAndTheInstallationSerial_whenABlockExpiresWithoutBecomingCurrent() {
        // Arrange
        // An earlier installation keeps the serial under test apart from the first serial ever issued
        this.install(bundleOf(block(TimeOfDay.AT_08_00)), START_GAME_TIME, at(TimeOfDay.AT_07_00));
        this.install(bundleOf(block(TimeOfDay.AT_08_00, REASONED_FISH), block(TimeOfDay.AT_10_00, GIFT)),
                START_GAME_TIME, at(TimeOfDay.AT_07_00));

        // Act
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_11_00), null, null, false);
        List<EndedAction> expired = this.state.takeExpiredActions();

        // Assert
        assertEquals(1, expired.size());
        assertEquals(FISH_REASON, expired.getFirst().reason());
        assertEquals(this.installedSerial(), expired.getFirst().installationSerial());
        assertNull(expired.getFirst().recipient());
    }

    @Test
    void proposesTheBlockActionWithTheInstallationSerial_andTheNextInstallationsSerialAfterReinstalling() {
        // Arrange
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned first = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);
        int firstSerial = this.installedSerial();

        // Act
        this.install(bundleOf(block(TimeOfDay.AT_08_00, FISH)), START_GAME_TIME, at(TimeOfDay.AT_08_00));
        ForegroundActionProposal.Planned second = this.next(START_GAME_TIME, TimeOfDay.AT_08_00);

        // Assert
        assertNotNull(first);
        assertNotNull(second);
        assertEquals(firstSerial, first.installationSerial());
        assertEquals(this.installedSerial(), second.installationSerial());
        assertNotEquals(first.installationSerial(), second.installationSerial());
    }

    // ---- helpers ----

    private int installedSerial() {
        InstalledAgenda installed = this.state.getInstalledAgenda();
        assertNotNull(installed);
        return installed.getInstallationSerial();
    }

    private void installBlockWithGiftThenAnEmptyBlock() {
        this.install(bundleOf(block(TimeOfDay.AT_08_00, GIFT), block(TimeOfDay.AT_10_00)),
                START_GAME_TIME, at(TimeOfDay.AT_08_00));
    }

    private StartWindowExpiryCause expireGiftWith(@Nullable ExecutionOrigin installedRunOrigin,
                                                  @Nullable EndedForegroundRun lastEndedRun,
                                                  boolean activityReactive) {
        this.state.advanceBlocksAndPauses(START_GAME_TIME + 900, at(TimeOfDay.AT_10_00), installedRunOrigin, lastEndedRun,
                activityReactive);
        List<ExecutionOutcome> expired = outcomesOf(this.state.takeExpiredActions());
        assertEquals(1, expired.size());
        return expired.getFirst().startWindowExpiryCause();
    }

    private void advanceTo(TimeOfDay dayTime) {
        this.state.advanceBlocksAndPauses(START_GAME_TIME, at(dayTime), null, null, NON_REACTIVE_ACTIVITY);
    }

    private static long exactWake(GameTicks offset) {
        return at(TimeOfDay.AT_07_00) + offset.getTicksAsInt();
    }

    private void install(PlanningBundle bundle, long gameTime, long dayTime) {
        this.state.install(bundle, new FixedDurationBehaviorCatalog(), AgendaTestBundles.rhythmOf(bundle), BREAK, gameTime, dayTime);
    }

    @Nullable
    private ForegroundActionProposal.Planned next(long gameTime, TimeOfDay dayTime) {
        return this.next(gameTime, at(dayTime), null);
    }

    @Nullable
    private ForegroundActionProposal.Planned next(long gameTime, long dayTime) {
        return this.next(gameTime, dayTime, null);
    }

    @Nullable
    private ForegroundActionProposal.Planned next(long gameTime, TimeOfDay dayTime, @Nullable EndedForegroundRun lastEnded) {
        return this.next(gameTime, at(dayTime), lastEnded);
    }

    @Nullable
    private ForegroundActionProposal.Planned next(long gameTime, long dayTime, @Nullable EndedForegroundRun lastEnded) {
        this.state.advanceBlocksAndPauses(gameTime, dayTime, null, lastEnded, NON_REACTIVE_ACTIVITY);
        return this.state.nextProposal(gameTime, dayTime, null, lastEnded, true);
    }

    private static void runToCompletion(ForegroundActionProposal.Planned proposal, long startGameTime, long endGameTime) {
        proposal.occurrence().reportAttemptStarted(startGameTime, STARTED_AT);
        proposal.occurrence().reportAttemptEnded(endedOutcome(proposal, ExecutionEndingReason.COMPLETED), endGameTime);
    }

    private static ExecutionOutcome endedOutcome(ForegroundActionProposal.Planned proposal, ExecutionEndingReason reason) {
        CivilDateTime startedAt = reason.impliesActionStarted() ? new CivilDateTime(0) : null;
        EndedAction endedAction = proposal.endedActionAt(reason, startedAt, new CivilDateTime(1), null);
        assertNotNull(endedAction);
        return endedAction.outcome();
    }

    private static EndedForegroundRun ended(ExecutionOrigin origin, long startedAtGameTime, long endedAtGameTime) {
        return new EndedForegroundRun(origin, startedAtGameTime, endedAtGameTime);
    }

    private static BehaviorInvocation behavior(BehaviorKey key) {
        return new BehaviorInvocation(key, "", InvocationArguments.NONE);
    }

    private static AgendaBlock block(TimeOfDay anchor) {
        return blockAt(anchor).build();
    }

    private static AgendaBlock block(TimeOfDay anchor, int maxLatenessMinutes) {
        return blockAt(anchor).maxLatenessMinutes(maxLatenessMinutes).build();
    }

    private static AgendaBlock block(TimeOfDay anchor, BehaviorInvocation action) {
        return blockAt(anchor).action(action).build();
    }

    private static AgendaBlock block(TimeOfDay anchor, @Nullable BehaviorInvocation action, AgendaGapFilling gapFilling) {
        return blockAt(anchor).action(action).gapFilling(gapFilling).build();
    }

}
