package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.situational.FakeSituationalRule;
import dev.breezes.settlements.application.ai.situational.SituationalRule;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.execution.CadenceMark;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForegroundActionExecutionStateTest {

    private static final BehaviorKey KEY = BehaviorKey.of("test_behavior");
    private static final BehaviorKey OTHER_KEY = BehaviorKey.of("other_behavior");
    private static final ClockTicks RUN_CEILING = ClockTicks.of(600);
    private static final long START_GAME_TIME = 10_000L;
    private static final CivilDateTime START_CIVIL = new CivilDateTime(50_000L);
    private static final ForegroundRunId RUN_ID = new ForegroundRunId(1);
    private static final BehaviorDisplayMetadata DISPLAY_INFO =
            BehaviorDisplayMetadata.builder()
                    .displayNameKey("test.display")
                    .iconItemId(ResourceLocation.withDefaultNamespace("stick"))
                    .build();

    private static final String REASON = "the garden needs tending";
    private static final int INSTALLATION_SERIAL = 3;

    private static final long SEED = 7L;

    private final BehaviorCadenceFacts cadenceFacts = new BehaviorCadenceFacts(new Random(SEED));
    private final ForegroundActionExecutionState state = new ForegroundActionExecutionState(this.cadenceFacts);
    private final List<ForegroundRunEnding> replacedRunEndings = new ArrayList<>();

    // ---- advance ----

    @Test
    void advance_whenNoRunInstalled_returnsNothing() {
        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME, START_CIVIL);

        // Assert
        assertNull(ending);
    }

    @Test
    void advance_whenActionIsUnfinished_ticksOncePerCallAndKeepsRunInstalled() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        ForegroundRunEnding first = this.state.advance(START_GAME_TIME + 1, START_CIVIL);
        ForegroundRunEnding second = this.state.advance(START_GAME_TIME + 2, START_CIVIL);

        // Assert
        assertNull(first);
        assertNull(second);
        assertEquals(2, action.ticks);
        assertTrue(this.state.hasInstalledRun());
    }

    @Test
    void advance_whenCivilTimeIsFrozen_keepsTickingEveryCall() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        int calls = 50;

        // Act
        for (int i = 1; i <= calls; i++) {
            assertNull(this.state.advance(START_GAME_TIME + i, START_CIVIL));
        }

        // Assert
        assertEquals(calls, action.ticks);
    }

    @Test
    void advance_whenActionFinishes_endsWithCompletedAndStopsOnce() {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(action, occurrence);
        action.finished = true;
        CivilDateTime endNow = new CivilDateTime(START_CIVIL.dayTime() + 40);

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 40, endNow);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.COMPLETED, ending.endingReason());
        ExecutionOutcome outcome = ending.endedAction().outcome();
        assertNotNull(outcome);
        assertEquals(KEY, outcome.behaviorKey());
        assertEquals(ExecutionOrigin.PLANNED_BLOCK_ACTION, outcome.origin());
        assertNull(outcome.situationalTier());
        assertEquals(START_CIVIL, outcome.startedAt());
        assertEquals(endNow, outcome.endedAt());
        assertEquals(ExecutionEndingReason.COMPLETED, outcome.endingReason());
        assertEquals(1, action.stops);
        assertFalse(this.state.hasInstalledRun());
        assertEquals(List.of(outcome), occurrence.reported);
    }

    @Test
    void advance_whenGameTimeReachesCeilingWhileCivilTimeIsFrozen_endsWithRunCeilingReached() {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(action, occurrence);
        long ceilingGameTime = START_GAME_TIME + RUN_CEILING.getTicks();

        // Act
        ForegroundRunEnding beforeCeiling = this.state.advance(ceilingGameTime - 1, START_CIVIL);
        ForegroundRunEnding atCeiling = this.state.advance(ceilingGameTime, START_CIVIL);

        // Assert
        assertNull(beforeCeiling);
        assertNotNull(atCeiling);
        assertEquals(ExecutionEndingReason.RUN_CEILING_REACHED, atCeiling.endingReason());
        assertEquals(ExecutionEndingReason.RUN_CEILING_REACHED, atCeiling.endedAction().outcome().endingReason());
        assertEquals(1, action.ticks);
        assertEquals(1, action.stops);
        assertEquals(1, occurrence.reported.size());
    }

    @Test
    void advance_withACivilCapFixedAtInstall_endsAtTheCapWithoutTickingAgain() {
        // Arrange
        FakeAction action = new FakeAction();
        CivilDateTime cap = new CivilDateTime(START_CIVIL.dayTime() + 30);
        this.installPlannedWithCap(action, cap);

        // Act
        ForegroundRunEnding beforeCap = this.state.advance(START_GAME_TIME + 1, new CivilDateTime(cap.dayTime() - 1));
        ForegroundRunEnding atCap = this.state.advance(START_GAME_TIME + 2, cap);

        // Assert
        assertNull(beforeCap);
        assertNotNull(atCap);
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, atCap.endingReason());
        assertEquals(cap, atCap.endedAction().outcome().endedAt());
        assertEquals(1, action.ticks);
        assertEquals(1, action.stops);
    }

    // ---- endRunAtReachedDeadline ----

    @Test
    void endRunAtReachedDeadline_atACivilCapFixedAtInstall_endsTheRunWithoutTickingTheAction() {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        CivilDateTime cap = new CivilDateTime(START_CIVIL.dayTime() + 30);
        this.state.tryInstall(RUN_ID, this.plannedProposal(occurrence), action, RUN_CEILING, cap, START_GAME_TIME,
                START_CIVIL);

        // Act
        ForegroundRunEnding atCap = this.state.endRunAtReachedDeadline(START_GAME_TIME + 1, cap);

        // Assert
        assertNotNull(atCap);
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, atCap.endingReason());
        assertEquals(0, action.ticks);
        assertEquals(1, action.stops);
        assertEquals(1, occurrence.reported.size());
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void endRunAtReachedDeadline_beforeTheCapAndTheCeiling_leavesTheRunInstalledAndUnadvanced() {
        // Arrange
        FakeAction action = new FakeAction();
        CivilDateTime cap = new CivilDateTime(START_CIVIL.dayTime() + 30);
        this.installPlannedWithCap(action, cap);
        long ceilingGameTime = START_GAME_TIME + RUN_CEILING.getTicks();

        // Act
        ForegroundRunEnding oneTickBeforeCap = this.state.endRunAtReachedDeadline(ceilingGameTime - 1,
                new CivilDateTime(cap.dayTime() - 1));

        // Assert
        assertNull(oneTickBeforeCap);
        assertEquals(0, action.ticks);
        assertEquals(0, action.stops);
        assertTrue(this.state.hasInstalledRun());
    }

    @Test
    void endRunAtReachedDeadline_atTheCeilingWhileCivilTimeIsFrozen_endsWithRunCeilingReached() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        long ceilingGameTime = START_GAME_TIME + RUN_CEILING.getTicks();

        // Act
        ForegroundRunEnding beforeCeiling = this.state.endRunAtReachedDeadline(ceilingGameTime - 1, START_CIVIL);
        ForegroundRunEnding atCeiling = this.state.endRunAtReachedDeadline(ceilingGameTime, START_CIVIL);

        // Assert
        assertNull(beforeCeiling);
        assertNotNull(atCeiling);
        assertEquals(ExecutionEndingReason.RUN_CEILING_REACHED, atCeiling.endingReason());
        assertEquals(0, action.ticks);
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void endRunAtReachedDeadline_whenNoRunInstalled_returnsNothing() {
        // Act
        ForegroundRunEnding ending = this.state.endRunAtReachedDeadline(START_GAME_TIME, START_CIVIL);

        // Assert
        assertNull(ending);
    }

    @Test
    void advance_whenTickThrows_stopsTheActionAndEndsWithExceptionWhileRunning() {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(action, occurrence);
        RuntimeException failure = new IllegalStateException("tick failed");
        action.tickFailure = failure;

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.EXCEPTION_WHILE_RUNNING, ending.endingReason());
        assertSame(failure, ending.actionFailure());
        assertNull(ending.stopFailure());
        assertEquals(ExecutionEndingReason.EXCEPTION_WHILE_RUNNING, ending.endedAction().outcome().endingReason());
        assertEquals(1, action.stops);
        assertFalse(this.state.hasInstalledRun());
        assertEquals(1, occurrence.reported.size());
    }

    @Test
    void advance_whenStopThrows_stillEndsTheRunAndReportsTheStopFailure() {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(action, occurrence);
        action.finished = true;
        RuntimeException stopFailure = new IllegalStateException("stop failed");
        action.stopFailure = stopFailure;

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.COMPLETED, ending.endingReason());
        assertSame(stopFailure, ending.stopFailure());
        assertFalse(this.state.hasInstalledRun());
        assertEquals(1, occurrence.reported.size());
    }

    @Test
    void advance_whenSituationalRunFinishes_carriesTheTierAndSituationalOrigin() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installSituationalCatalog(action, SituationalTier.DUTY);
        action.finished = true;

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionOrigin.SITUATIONAL, ending.endedAction().outcome().origin());
        assertEquals(SituationalTier.DUTY, ending.endedAction().outcome().situationalTier());
        assertEquals(KEY, ending.endedAction().outcome().behaviorKey());
    }

    @Test
    void advance_whenPreparedActionFinishes_endsCleanlyWithoutAnOutcome() {
        // Arrange
        FakeAction action = new FakeAction();
        ForegroundActionInstallResult result = this.state.tryInstall(RUN_ID,
                new ForegroundActionProposal.SituationalPrepared(rule(SituationalTier.EMERGENCY), action, RUN_CEILING),
                action, RUN_CEILING, null, START_GAME_TIME, START_CIVIL);
        action.finished = true;

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertTrue(result.wasInstalled());
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.COMPLETED, ending.endingReason());
        assertNull(ending.endedAction());
        assertEquals(1, action.stops);
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void advance_whenOccurrenceIsTold_theRunIsAlreadyCleared() {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(action, occurrence);
        action.finished = true;

        // Act
        this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertEquals(List.of(false), occurrence.runInstalledWhenTold);
    }

    // ---- stopInstalledRun ----

    @ParameterizedTest
    @EnumSource(value = ExecutionEndingReason.class,
            names = {"ACTIVITY_NO_LONGER_ADMITS", "CLOCK_JUMP_DETECTED", "RUNTIME_RETIRED"})
    void stopInstalledRun_forEachRequestableReason_endsWithThatReasonAndStopsOnce(ExecutionEndingReason reason) {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(action, occurrence);
        CivilDateTime stopNow = new CivilDateTime(START_CIVIL.dayTime() + 7);

        // Act
        ForegroundRunEnding ending = this.state.stopInstalledRun(reason, null, START_GAME_TIME, stopNow);

        // Assert
        assertNotNull(ending);
        assertEquals(reason, ending.endingReason());
        assertEquals(reason, ending.endedAction().outcome().endingReason());
        assertEquals(START_CIVIL, ending.endedAction().outcome().startedAt());
        assertEquals(stopNow, ending.endedAction().outcome().endedAt());
        assertNull(ending.endedAction().outcome().displacingBehaviorKey());
        assertEquals(1, action.stops);
        assertFalse(this.state.hasInstalledRun());
        assertEquals(1, occurrence.reported.size());
    }

    @Test
    void stopInstalledRun_whenDisplaced_carriesTheDisplacingBehaviorKey() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        ForegroundRunEnding ending = this.state.stopInstalledRun(
                ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION, OTHER_KEY, START_GAME_TIME, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION, ending.endedAction().outcome().endingReason());
        assertEquals(OTHER_KEY, ending.endedAction().outcome().displacingBehaviorKey());
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionEndingReason.class, names = {
            "COMPLETED", "MISSING_FROM_CATALOG", "PRECONDITIONS_FAILED", "START_WINDOW_EXPIRED",
            "EXCEPTION_BEFORE_START", "EXCEPTION_WHILE_RUNNING", "RUN_CEILING_REACHED", "BLOCK_BOUNDARY_CAP_REACHED"})
    void stopInstalledRun_forAReasonNoCallerMayRequest_throwsAndLeavesTheRunInstalled(ExecutionEndingReason reason) {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        assertThrows(IllegalArgumentException.class, () -> this.state.stopInstalledRun(reason, null, START_GAME_TIME, START_CIVIL));

        // Assert
        assertTrue(this.state.hasInstalledRun());
        assertEquals(0, action.stops);
    }

    @Test
    void stopInstalledRun_whenDisplacingKeyAccompaniesAnotherReason_throws() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        assertThrows(IllegalArgumentException.class, () -> this.state.stopInstalledRun(
                ExecutionEndingReason.RUNTIME_RETIRED, OTHER_KEY, START_GAME_TIME, START_CIVIL));

        // Assert
        assertTrue(this.state.hasInstalledRun());
    }

    @Test
    void stopInstalledRun_whenNoRunInstalled_doesNothing() {
        // Act
        ForegroundRunEnding ending = this.state.stopInstalledRun(ExecutionEndingReason.RUNTIME_RETIRED, null, START_GAME_TIME, START_CIVIL);

        // Assert
        assertNull(ending);
    }

    // ---- civil cap ----

    @Test
    void advance_whenACappedProtectedRunReachesItsCap_endsAndRunsCleanup() {
        // Arrange
        FakeAction action = new FakeAction();
        action.interruptible = false;
        CivilDateTime cap = new CivilDateTime(START_CIVIL.dayTime() + 30);
        this.installPlannedWithCap(action, cap);

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, cap);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, ending.endingReason());
        assertEquals(1, action.stops);
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void advance_whenTheRunWasInstalledWithoutACap_ignoresCivilTime() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        CivilDateTime farLater = new CivilDateTime(START_CIVIL.dayTime() + 100_000);

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, farLater);

        // Assert
        assertNull(ending);
        assertTrue(this.state.hasInstalledRun());
    }

    @Test
    void tryReplace_withACivilCap_installsTheCandidateWithThatCap() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));
        FakeAction candidate = new FakeAction();
        CivilDateTime cap = new CivilDateTime(START_CIVIL.dayTime() + 30);
        this.state.tryReplace(RUN_ID, displacingProposal(SituationalTier.REACTIVE), candidate, RUN_CEILING, cap,
                START_GAME_TIME, START_CIVIL, this.replacedRunEndings::add);

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, cap);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, ending.endingReason());
    }

    // ---- lastEndedRun ----

    @Test
    void lastEndedRun_beforeAnyRunEnds_isAbsent() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));

        // Act and Assert
        assertNull(this.state.lastEndedRun());
    }

    @Test
    void lastEndedRun_afterCompletion_recordsTheOriginAndBothGameTimes() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        action.finished = true;

        // Act
        this.state.advance(START_GAME_TIME + 40, START_CIVIL);

        // Assert
        assertEquals(new EndedForegroundRun(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, START_GAME_TIME + 40),
                this.state.lastEndedRun());
    }

    @Test
    void lastEndedRun_afterAnExternalStop_recordsTheSituationalOrigin() {
        // Arrange
        this.installSituationalCatalog(new FakeAction(), SituationalTier.REACTIVE);

        // Act
        this.state.stopInstalledRun(ExecutionEndingReason.ACTIVITY_NO_LONGER_ADMITS, null, START_GAME_TIME + 7, START_CIVIL);

        // Assert
        assertEquals(new EndedForegroundRun(ExecutionOrigin.SITUATIONAL, START_GAME_TIME, START_GAME_TIME + 7),
                this.state.lastEndedRun());
    }

    @Test
    void lastEndedRun_afterTheCeilingIsReached_isRecorded() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));
        long ceilingTime = START_GAME_TIME + RUN_CEILING.getTicks();

        // Act
        this.state.advance(ceilingTime, START_CIVIL);

        // Assert
        assertEquals(ceilingTime, this.state.lastEndedRun().endedAtGameTime());
    }

    @Test
    void lastEndedRun_afterATickThrows_isRecorded() {
        // Arrange
        FakeAction action = new FakeAction();
        action.tickFailure = new IllegalStateException("tick failed");
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        this.state.advance(START_GAME_TIME + 3, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 3, this.state.lastEndedRun().endedAtGameTime());
    }

    @Test
    void lastEndedRun_afterADisplacement_recordsTheDisplacedRunNotTheCandidate() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));

        // Act
        this.displaceWith(new FakeAction(), SituationalTier.REACTIVE);

        // Assert
        assertEquals(new EndedForegroundRun(ExecutionOrigin.PLANNED_BLOCK_ACTION, START_GAME_TIME, START_GAME_TIME),
                this.state.lastEndedRun());
        assertTrue(this.state.hasInstalledRun());
    }

    @Test
    void lastEndedRun_afterAFailedStartIsReported_keepsTheEarlierEndedRun() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));
        this.state.stopInstalledRun(ExecutionEndingReason.RUNTIME_RETIRED, null, START_GAME_TIME + 5, START_CIVIL);
        EndedForegroundRun beforeFailures = this.state.lastEndedRun();
        FakeAction preconditionsFail = new FakeAction();
        preconditionsFail.preconditionsMet = false;
        FakeAction startThrows = new FakeAction();
        startThrows.startFailure = new IllegalStateException("start failed");

        // Act
        this.state.tryInstall(RUN_ID, this.plannedProposal(new RecordingOccurrence(this.state)), preconditionsFail,
                RUN_CEILING, null, START_GAME_TIME + 50, START_CIVIL);
        this.state.tryInstall(RUN_ID, this.plannedProposal(new RecordingOccurrence(this.state)), startThrows,
                RUN_CEILING, null, START_GAME_TIME + 60, START_CIVIL);
        this.state.rejectMissingCatalogBehavior(this.plannedProposal(new RecordingOccurrence(this.state)),
                START_GAME_TIME + 70, START_CIVIL);

        // Assert
        assertSame(beforeFailures, this.state.lastEndedRun());
    }

    // ---- tryInstall ----

    @Test
    void install_whenPlannedAndStarted_exposesTheRunsChannelsAndClearsThemWhenItEnds() {
        // Arrange
        FakeAction action = new FakeAction();
        action.channels = Set.of(BehaviorChannel.MOVEMENT, BehaviorChannel.SOCIAL);

        // Act
        ForegroundActionInstallResult result = this.installPlanned(action, new RecordingOccurrence(this.state));
        Set<BehaviorChannel> channelsWhileRunning = this.state.occupiedChannels();
        this.state.stopInstalledRun(ExecutionEndingReason.RUNTIME_RETIRED, null, START_GAME_TIME, START_CIVIL);

        // Assert
        assertTrue(result.wasInstalled());
        assertEquals(Set.of(BehaviorChannel.MOVEMENT, BehaviorChannel.SOCIAL), channelsWhileRunning);
        assertTrue(this.state.occupiedChannels().isEmpty());
        assertNull(this.state.displayInfo());
    }

    @Test
    void install_whenARunIsAlreadyInstalled_isRejectedWithoutStartingTheNewAction() {
        // Arrange
        FakeAction installed = new FakeAction();
        this.installPlanned(installed, new RecordingOccurrence(this.state));
        FakeAction rejected = new FakeAction();

        // Act
        assertThrows(IllegalStateException.class, () -> this.installPlanned(rejected, new RecordingOccurrence(this.state)));

        // Assert
        assertEquals(0, rejected.starts);
        assertTrue(this.state.hasInstalledRun());
        assertEquals(0, installed.stops);
    }

    @Test
    void install_whenPlannedKeyIsMissingFromCatalog_endsOnceWithMissingFromCatalog() {
        // Arrange
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);

        // Act
        ForegroundActionInstallResult result = this.state.rejectMissingCatalogBehavior(this.plannedProposal(occurrence), START_GAME_TIME, START_CIVIL);

        // Assert
        assertEquals(ForegroundActionInstallStatus.MISSING_FROM_CATALOG, result.status());
        this.assertSingleFailedStartOutcome(result, occurrence, ExecutionEndingReason.MISSING_FROM_CATALOG);
    }

    @Test
    void install_whenPlannedPreconditionsFail_endsOnceWithPreconditionsFailedAndNeverStops() {
        // Arrange
        FakeAction action = new FakeAction();
        action.preconditionsMet = false;
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);

        // Act
        ForegroundActionInstallResult result = this.installPlanned(action, occurrence);

        // Assert
        assertEquals(ForegroundActionInstallStatus.PRECONDITIONS_FAILED, result.status());
        this.assertSingleFailedStartOutcome(result, occurrence, ExecutionEndingReason.PRECONDITIONS_FAILED);
        assertEquals(0, action.starts);
        assertEquals(0, action.stops);
    }

    @Test
    void install_whenPlannedPreconditionsThrow_endsOnceWithExceptionBeforeStartAndNeverStops() {
        // Arrange
        FakeAction action = new FakeAction();
        RuntimeException failure = new IllegalStateException("preconditions failed");
        action.preconditionsFailure = failure;
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);

        // Act
        ForegroundActionInstallResult result = this.installPlanned(action, occurrence);

        // Assert
        assertEquals(ForegroundActionInstallStatus.PRECONDITIONS_THREW, result.status());
        assertSame(failure, result.failure());
        this.assertSingleFailedStartOutcome(result, occurrence, ExecutionEndingReason.EXCEPTION_BEFORE_START);
        assertEquals(0, action.starts);
        assertEquals(0, action.stops);
    }

    @Test
    void install_whenPlannedStartThrows_endsOnceWithExceptionBeforeStartAndNeverStops() {
        // Arrange
        FakeAction action = new FakeAction();
        RuntimeException failure = new IllegalStateException("start failed");
        action.startFailure = failure;
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);

        // Act
        ForegroundActionInstallResult result = this.installPlanned(action, occurrence);

        // Assert
        assertEquals(ForegroundActionInstallStatus.START_THREW, result.status());
        assertSame(failure, result.failure());
        this.assertSingleFailedStartOutcome(result, occurrence, ExecutionEndingReason.EXCEPTION_BEFORE_START);
        assertEquals(0, action.stops);
    }

    @Test
    void install_whenSituationalKeyIsMissingFromCatalog_reportsWhyWithoutAnOutcome() {
        // Act
        ForegroundActionInstallResult result = this.state.rejectMissingCatalogBehavior(
                this.situationalProposal(SituationalTier.REACTIVE), START_GAME_TIME, START_CIVIL);

        // Assert
        assertEquals(ForegroundActionInstallStatus.MISSING_FROM_CATALOG, result.status());
        assertNull(result.endedAction());
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void install_whenSituationalPreconditionsFail_reportsWhyWithoutAnOutcome() {
        // Arrange
        FakeAction action = new FakeAction();
        action.preconditionsMet = false;

        // Act
        ForegroundActionInstallResult result = this.installSituationalCatalog(action, SituationalTier.OPPORTUNISTIC);

        // Assert
        assertEquals(ForegroundActionInstallStatus.PRECONDITIONS_FAILED, result.status());
        assertNull(result.endedAction());
        assertFalse(this.state.hasInstalledRun());
        assertEquals(0, action.stops);
    }

    @Test
    void install_whenSituationalPreconditionsThrow_reportsTheFailureWithoutAnOutcome() {
        // Arrange
        FakeAction action = new FakeAction();
        RuntimeException failure = new IllegalStateException("probe failed");
        action.preconditionsFailure = failure;

        // Act
        ForegroundActionInstallResult result = this.installSituationalCatalog(action, SituationalTier.OPPORTUNISTIC);

        // Assert
        assertEquals(ForegroundActionInstallStatus.PRECONDITIONS_THREW, result.status());
        assertSame(failure, result.failure());
        assertNull(result.endedAction());
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void install_whenSituationalStartThrows_endsOnceWithExceptionBeforeStartAndTheTier() {
        // Arrange
        FakeAction action = new FakeAction();
        action.startFailure = new IllegalStateException("start failed");

        // Act
        ForegroundActionInstallResult result = this.installSituationalCatalog(action, SituationalTier.REACTIVE);

        // Assert
        assertEquals(ForegroundActionInstallStatus.START_THREW, result.status());
        assertNotNull(result.endedAction());
        ExecutionOutcome outcome = result.endedAction().outcome();
        assertEquals(ExecutionEndingReason.EXCEPTION_BEFORE_START, outcome.endingReason());
        assertEquals(ExecutionOrigin.SITUATIONAL, outcome.origin());
        assertEquals(SituationalTier.REACTIVE, outcome.situationalTier());
        assertNull(outcome.startedAt());
        assertEquals(0, action.stops);
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void install_whenPreparedActionStartThrows_producesNoOutcomeAndNeverStops() {
        // Arrange
        FakeAction action = new FakeAction();
        action.startFailure = new IllegalStateException("start failed");

        // Act
        ForegroundActionInstallResult result = this.state.tryInstall(RUN_ID,
                new ForegroundActionProposal.SituationalPrepared(rule(SituationalTier.EMERGENCY), action, RUN_CEILING),
                action, RUN_CEILING, null, START_GAME_TIME, START_CIVIL);

        // Assert
        assertEquals(ForegroundActionInstallStatus.START_THREW, result.status());
        assertNull(result.endedAction());
        assertEquals(0, action.stops);
    }

    @Test
    void install_whenPlannedStarts_tellsItsOccurrenceOnce() {
        // Arrange
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);

        // Act
        this.installPlanned(new FakeAction(), occurrence);

        // Assert
        assertEquals(1, occurrence.started);
    }

    @Test
    void install_whenPlannedStartThrows_neverTellsItsOccurrenceItStarted() {
        // Arrange
        FakeAction action = new FakeAction();
        action.startFailure = new IllegalStateException("start failed");
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);

        // Act
        this.installPlanned(action, occurrence);

        // Assert
        assertEquals(0, occurrence.started);
    }

    @Test
    void hungerDrainModifier_followsTheInstalledActionAndIsNeutralWhenNothingRuns() {
        // Arrange
        FakeAction action = new FakeAction();
        action.hungerModifier = 2.5;
        double beforeInstall = this.state.hungerDrainModifier();

        // Act
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Assert
        assertEquals(1.0, beforeInstall);
        assertEquals(2.5, this.state.hungerDrainModifier());
    }

    // ---- tryReplace ----

    @Test
    void tryReplace_whenCandidatePreconditionsFail_leavesTheInstalledRunRunning() {
        // Arrange
        FakeAction installed = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(installed, occurrence);
        FakeAction candidate = new FakeAction();
        candidate.preconditionsMet = false;

        // Act
        ForegroundActionInstallResult result = this.displaceWith(candidate, SituationalTier.REACTIVE);

        // Assert
        assertEquals(ForegroundActionInstallStatus.PRECONDITIONS_FAILED, result.status());
        assertTrue(this.replacedRunEndings.isEmpty());
        assertTrue(this.state.hasInstalledRun());
        assertSame(installed, this.state.installedRun().getAction());
        assertEquals(0, installed.stops);
        assertTrue(occurrence.reported.isEmpty());
        assertEquals(0, candidate.starts);
    }

    @Test
    void tryReplace_whenCandidatePreconditionsThrow_leavesTheInstalledRunRunning() {
        // Arrange
        FakeAction installed = new FakeAction();
        this.installPlanned(installed, new RecordingOccurrence(this.state));
        FakeAction candidate = new FakeAction();
        candidate.preconditionsFailure = new IllegalStateException("probe failed");

        // Act
        ForegroundActionInstallResult result = this.displaceWith(candidate, SituationalTier.REACTIVE);

        // Assert
        assertEquals(ForegroundActionInstallStatus.PRECONDITIONS_THREW, result.status());
        assertTrue(this.replacedRunEndings.isEmpty());
        assertSame(installed, this.state.installedRun().getAction());
        assertEquals(0, installed.stops);
    }

    @Test
    void tryReplace_whenCandidatePreconditionsPass_reportsTheEndedRunBeforeStartingTheCandidate() {
        // Arrange
        List<String> events = new ArrayList<>();
        FakeAction installed = new FakeAction();
        installed.id = "installed";
        installed.events = events;
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(installed, occurrence);
        FakeAction candidate = new FakeAction();
        candidate.id = "candidate";
        candidate.events = events;
        List<Boolean> runInstalledWhenReported = new ArrayList<>();

        // Act
        ForegroundActionInstallResult result = this.state.tryReplace(RUN_ID,
                displacingProposal(SituationalTier.REACTIVE), candidate, RUN_CEILING, null, START_GAME_TIME, START_CIVIL,
                ending -> {
                    events.add("replaced:reported");
                    runInstalledWhenReported.add(this.state.hasInstalledRun());
                    this.replacedRunEndings.add(ending);
                });

        // Assert
        assertTrue(result.wasInstalled());
        assertEquals(List.of("installed:start", "installed:stop", "replaced:reported", "candidate:start"), events);
        assertEquals(List.of(false), runInstalledWhenReported);
        assertSame(candidate, this.state.installedRun().getAction());
        ForegroundRunEnding displaced = this.replacedRunEndings.getFirst();
        assertEquals(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION, displaced.endingReason());
        assertEquals(OTHER_KEY, displaced.endedAction().outcome().displacingBehaviorKey());
        assertEquals(List.of(displaced.endedAction().outcome()), occurrence.reported);
    }

    @Test
    void tryReplace_whenTheHandlerInstallsARun_throwsWithoutStartingTheCandidate() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));
        FakeAction candidate = new FakeAction();
        FakeAction installedByHandler = new FakeAction();

        // Act and Assert
        assertThrows(IllegalStateException.class, () -> this.state.tryReplace(RUN_ID,
                displacingProposal(SituationalTier.REACTIVE), candidate, RUN_CEILING, null, START_GAME_TIME, START_CIVIL,
                ending -> this.installSituationalCatalog(installedByHandler, SituationalTier.REACTIVE)));
        assertEquals(0, candidate.starts);
        assertSame(installedByHandler, this.state.installedRun().getAction());
    }

    @Test
    void tryReplace_whenCandidateStartThrows_theDisplacedRunStaysGone() {
        // Arrange
        FakeAction installed = new FakeAction();
        this.installPlanned(installed, new RecordingOccurrence(this.state));
        FakeAction candidate = new FakeAction();
        candidate.startFailure = new IllegalStateException("start failed");

        // Act
        ForegroundActionInstallResult result = this.displaceWith(candidate, SituationalTier.REACTIVE);

        // Assert
        assertEquals(ForegroundActionInstallStatus.START_THREW, result.status());
        assertEquals(1, this.replacedRunEndings.size());
        assertEquals(1, installed.stops);
        assertFalse(this.state.hasInstalledRun());
    }

    @Test
    void tryReplace_whenCandidateIsAPreparedAction_reportsNoDisplacingBehaviorKey() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));
        FakeAction combat = new FakeAction();

        // Act
        ForegroundActionInstallResult result = this.state.tryReplace(RUN_ID,
                new ForegroundActionProposal.SituationalPrepared(rule(SituationalTier.EMERGENCY), combat, RUN_CEILING),
                combat, RUN_CEILING, null, START_GAME_TIME, START_CIVIL, this.replacedRunEndings::add);

        // Assert
        assertTrue(result.wasInstalled());
        assertNull(this.replacedRunEndings.getFirst().endedAction().outcome().displacingBehaviorKey());
    }

    @Test
    void tryReplace_whenNoRunIsInstalled_throws() {
        // Act and Assert
        assertThrows(IllegalStateException.class, () -> this.displaceWith(new FakeAction(), SituationalTier.REACTIVE));
    }

    @Test
    void tryReplace_whenCandidateIsPlanned_throwsAndLeavesTheInstalledRunRunning() {
        // Arrange
        FakeAction installed = new FakeAction();
        this.installPlanned(installed, new RecordingOccurrence(this.state));
        FakeAction planned = new FakeAction();

        // Act and Assert
        assertThrows(IllegalArgumentException.class, () -> this.state.tryReplace(RUN_ID,
                this.plannedProposal(new RecordingOccurrence(this.state)), planned, RUN_CEILING, null, START_GAME_TIME,
                START_CIVIL, this.replacedRunEndings::add));
        assertSame(installed, this.state.installedRun().getAction());
        assertEquals(0, installed.stops);
    }

    // ---- cadence facts ----

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void tryInstall_whenPreconditionsFail_recordsAFailedAttemptAndNoRunEnding(boolean planned) {
        // Arrange
        FakeAction action = new FakeAction();
        action.preconditionsMet = false;

        // Act
        this.install(action, planned);

        // Assert
        assertEquals(START_GAME_TIME, this.markTime(KEY, CadenceFactKind.ATTEMPT_FAILED));
        assertNull(this.cadenceFacts.latest(KEY, CadenceFactKind.RUN_ENDED));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void tryInstall_whenPreconditionsThrow_recordsAFailedAttempt(boolean planned) {
        // Arrange
        FakeAction action = new FakeAction();
        action.preconditionsFailure = new IllegalStateException("probe failed");

        // Act
        this.install(action, planned);

        // Assert
        assertEquals(START_GAME_TIME, this.markTime(KEY, CadenceFactKind.ATTEMPT_FAILED));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void tryInstall_whenStartThrows_recordsAFailedAttemptAndNoRunEnding(boolean planned) {
        // Arrange
        FakeAction action = new FakeAction();
        action.startFailure = new IllegalStateException("start failed");

        // Act
        this.install(action, planned);

        // Assert
        assertEquals(START_GAME_TIME, this.markTime(KEY, CadenceFactKind.ATTEMPT_FAILED));
        assertNull(this.cadenceFacts.latest(KEY, CadenceFactKind.RUN_ENDED));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rejectMissingCatalogBehavior_recordsAFailedAttempt(boolean planned) {
        // Arrange
        ForegroundActionProposal proposal = planned
                ? this.plannedProposal(new RecordingOccurrence(this.state))
                : this.situationalProposal(SituationalTier.REACTIVE);

        // Act
        this.state.rejectMissingCatalogBehavior(proposal, START_GAME_TIME + 3, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 3, this.markTime(KEY, CadenceFactKind.ATTEMPT_FAILED));
    }

    @Test
    void tryInstall_whenPlannedAttemptFailsToStart_reportsTheEndAtTheGameTimeOfTheCall() {
        // Arrange
        FakeAction action = new FakeAction();
        action.preconditionsMet = false;
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);

        // Act
        this.installPlanned(action, occurrence);

        // Assert
        assertEquals(List.of(START_GAME_TIME), occurrence.endedGameTimes);
        assertTrue(occurrence.startedGameTimes.isEmpty());
    }

    @Test
    void advance_whenPlannedRunStartsAndEnds_reportsEachAtTheGameTimeOfItsCall() {
        // Arrange
        FakeAction action = new FakeAction();
        RecordingOccurrence occurrence = new RecordingOccurrence(this.state);
        this.installPlanned(action, occurrence);
        action.finished = true;
        long endGameTime = START_GAME_TIME + 40;
        CivilDateTime endCivil = new CivilDateTime(START_CIVIL.dayTime() + 40);

        // Act
        this.state.advance(endGameTime, endCivil);

        // Assert
        assertEquals(List.of(START_GAME_TIME), occurrence.startedGameTimes);
        assertEquals(List.of(START_CIVIL), occurrence.reportedCivilStartTimes);
        assertEquals(List.of(endGameTime), occurrence.endedGameTimes);
    }

    @Test
    void tryInstall_whenTheActionStarts_recordsNoFact() {
        // Act
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));

        // Assert
        for (CadenceFactKind kind : CadenceFactKind.values()) {
            assertNull(this.cadenceFacts.latest(KEY, kind), kind.name());
        }
    }

    @Test
    void tryReplace_whenTheCandidateIsRefused_recordsTheCandidatesFailedAttemptAndNoRunEnding() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));
        FakeAction candidate = new FakeAction();
        candidate.preconditionsMet = false;

        // Act
        this.state.tryReplace(RUN_ID, displacingProposal(SituationalTier.REACTIVE), candidate, RUN_CEILING, null,
                START_GAME_TIME + 9, START_CIVIL, this.replacedRunEndings::add);

        // Assert
        assertEquals(START_GAME_TIME + 9, this.markTime(OTHER_KEY, CadenceFactKind.ATTEMPT_FAILED));
        assertNull(this.cadenceFacts.latest(OTHER_KEY, CadenceFactKind.RUN_ENDED));
        assertNull(this.cadenceFacts.latest(KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void tryReplace_whenTheCandidatePasses_recordsTheOutgoingRunEndingAtTheCallsGameTime() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));

        // Act
        this.state.tryReplace(RUN_ID, displacingProposal(SituationalTier.REACTIVE), new FakeAction(), RUN_CEILING, null,
                START_GAME_TIME + 9, START_CIVIL, this.replacedRunEndings::add);

        // Assert
        assertEquals(START_GAME_TIME + 9, this.markTime(KEY, CadenceFactKind.RUN_ENDED));
        assertNull(this.cadenceFacts.latest(OTHER_KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void advance_whenTheActionCompletes_recordsARunEndingAtThatTick() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        action.finished = true;

        // Act
        this.state.advance(START_GAME_TIME + 40, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 40, this.markTime(KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void advance_whenTheCeilingIsReached_recordsARunEndingAtThatTick() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));
        long ceilingGameTime = START_GAME_TIME + RUN_CEILING.getTicks();

        // Act
        this.state.advance(ceilingGameTime, START_CIVIL);

        // Assert
        assertEquals(ceilingGameTime, this.markTime(KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void advance_whenTheTickThrows_recordsARunEndingAtThatTick() {
        // Arrange
        FakeAction action = new FakeAction();
        action.tickFailure = new IllegalStateException("tick failed");
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        this.state.advance(START_GAME_TIME + 7, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 7, this.markTime(KEY, CadenceFactKind.RUN_ENDED));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionEndingReason.class, names = {"DISPLACED_BY_ANOTHER_ACTION", "ACTIVITY_NO_LONGER_ADMITS",
            "CLOCK_JUMP_DETECTED", "RUNTIME_RETIRED"})
    void stopInstalledRun_recordsARunEndingAtTheCallsGameTime(ExecutionEndingReason reason) {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));

        // Act
        this.state.stopInstalledRun(reason, null, START_GAME_TIME + 11, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 11, this.markTime(KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void stopInstalledRun_whenTheActionsStopThrows_stillRecordsTheRunEnding() {
        // Arrange
        FakeAction action = new FakeAction();
        action.stopFailure = new IllegalStateException("stop failed");
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        this.state.stopInstalledRun(ExecutionEndingReason.RUNTIME_RETIRED, null, START_GAME_TIME + 11, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 11, this.markTime(KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void stopInstalledRun_whenNoRunIsInstalled_recordsNothing() {
        // Act
        this.state.stopInstalledRun(ExecutionEndingReason.RUNTIME_RETIRED, null, START_GAME_TIME, START_CIVIL);

        // Assert
        assertNull(this.cadenceFacts.latest(KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void advance_whenTheActionReportedAnEffect_stampsItWithTheTickItWasRaisedOnEvenIfTheRunEndsLater() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        long effectTick = START_GAME_TIME + 100;
        long endTick = START_GAME_TIME + 250;
        action.duringAdvance = () -> action.effectReportPending = true;

        // Act
        this.state.advance(effectTick, START_CIVIL);
        action.duringAdvance = null;
        action.finished = true;
        this.state.advance(endTick, START_CIVIL);

        // Assert
        assertEquals(effectTick, this.markTime(KEY, CadenceFactKind.EFFECT_COMMITTED));
        assertEquals(endTick, this.markTime(KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void advance_whenTheActionReportedAFailedAttempt_stampsItWithTheTickItWasRaisedOn() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        action.duringAdvance = () -> action.failedAttemptReportPending = true;

        // Act
        this.state.advance(START_GAME_TIME + 100, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 100, this.markTime(KEY, CadenceFactKind.ATTEMPT_FAILED));
        assertNull(this.cadenceFacts.latest(KEY, CadenceFactKind.EFFECT_COMMITTED));
    }

    @Test
    void advance_whenNothingNewWasReported_leavesTheEarlierReportsMarkUnchanged() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        action.duringAdvance = () -> action.effectReportPending = true;
        this.state.advance(START_GAME_TIME + 100, START_CIVIL);
        CadenceMark effectMark = this.cadenceFacts.latest(KEY, CadenceFactKind.EFFECT_COMMITTED);
        action.duringAdvance = null;

        // Act
        this.state.advance(START_GAME_TIME + 101, START_CIVIL);
        this.state.advance(START_GAME_TIME + 102, START_CIVIL);

        // Assert
        assertSame(effectMark, this.cadenceFacts.latest(KEY, CadenceFactKind.EFFECT_COMMITTED));
    }

    @Test
    void tryInstall_whenTheActionReportsAnEffectWhileStarting_stampsItWithTheStartTick() {
        // Arrange
        FakeAction action = new FakeAction();
        action.duringStart = () -> action.effectReportPending = true;

        // Act
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Assert
        assertEquals(START_GAME_TIME, this.markTime(KEY, CadenceFactKind.EFFECT_COMMITTED));
    }

    @Test
    void tryInstall_whenTheActionReportsAFailedAttemptWhileStarting_recordsItAtTheStartTickAndKeepsTheRun() {
        // Arrange
        FakeAction action = new FakeAction();
        action.duringStart = () -> action.failedAttemptReportPending = true;

        // Act
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Assert
        assertEquals(START_GAME_TIME, this.markTime(KEY, CadenceFactKind.ATTEMPT_FAILED));
        assertTrue(this.state.hasInstalledRun());
    }

    @Test
    void stopInstalledRun_whenTheActionReportsAnEffectWhileStopping_stampsItWithTheStopTick() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        action.duringStop = () -> action.effectReportPending = true;

        // Act
        this.state.stopInstalledRun(ExecutionEndingReason.RUNTIME_RETIRED, null, START_GAME_TIME + 30, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 30, this.markTime(KEY, CadenceFactKind.EFFECT_COMMITTED));
    }

    @Test
    void advance_whenTheTickReportsAnEffectThenThrows_stampsTheEffectWithThatTick() {
        // Arrange
        FakeAction action = new FakeAction();
        action.tickFailure = new IllegalStateException("tick failed");
        action.duringAdvance = () -> action.effectReportPending = true;
        this.installPlanned(action, new RecordingOccurrence(this.state));

        // Act
        this.state.advance(START_GAME_TIME + 60, START_CIVIL);

        // Assert
        assertEquals(START_GAME_TIME + 60, this.markTime(KEY, CadenceFactKind.EFFECT_COMMITTED));
    }

    @Test
    void recording_whenThePreparedActionHasNoCatalogKey_recordsNothingForAnyBehavior() {
        // Arrange
        FakeAction combat = new FakeAction();
        combat.duringAdvance = () -> {
            combat.effectReportPending = true;
            combat.failedAttemptReportPending = true;
        };
        this.state.tryInstall(RUN_ID,
                new ForegroundActionProposal.SituationalPrepared(rule(SituationalTier.EMERGENCY), combat, RUN_CEILING),
                combat, RUN_CEILING, null, START_GAME_TIME, START_CIVIL);
        combat.finished = true;

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);
        FakeAction refused = new FakeAction();
        refused.preconditionsMet = false;
        this.state.tryInstall(RUN_ID,
                new ForegroundActionProposal.SituationalPrepared(rule(SituationalTier.EMERGENCY), refused, RUN_CEILING),
                refused, RUN_CEILING, null, START_GAME_TIME + 2, START_CIVIL);

        // Assert
        assertNotNull(ending);
        for (CadenceFactKind kind : CadenceFactKind.values()) {
            assertNull(this.cadenceFacts.latest(KEY, kind), kind.name());
            assertNull(this.cadenceFacts.latest(OTHER_KEY, kind), kind.name());
        }
    }

    // ---- ended action facts ----

    @Test
    void endedAction_whenPlannedRunCompletes_carriesReasonAndSerialWithoutRecipient() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        action.finished = true;

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertPlannedFacts(ending.endedAction());
    }

    @Test
    void endedAction_whenPlannedRunReachesItsCap_carriesReasonAndSerialWithoutRecipient() {
        // Arrange
        CivilDateTime cap = new CivilDateTime(START_CIVIL.dayTime() + 30);
        this.installPlannedWithCap(new FakeAction(), cap);

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, cap);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, ending.endedAction().outcome().endingReason());
        assertPlannedFacts(ending.endedAction());
    }

    @Test
    void endedAction_whenPlannedRunReachesItsCeiling_carriesReasonAndSerialWithoutRecipient() {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + RUN_CEILING.getTicks(), START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertEquals(ExecutionEndingReason.RUN_CEILING_REACHED, ending.endedAction().outcome().endingReason());
        assertPlannedFacts(ending.endedAction());
    }

    @Test
    void endedAction_whenPlannedRunThrowsWhileRunning_carriesReasonAndSerialWithoutRecipient() {
        // Arrange
        FakeAction action = new FakeAction();
        this.installPlanned(action, new RecordingOccurrence(this.state));
        action.tickFailure = new IllegalStateException("tick failed");

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertPlannedFacts(ending.endedAction());
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionEndingReason.class,
            names = {"DISPLACED_BY_ANOTHER_ACTION", "ACTIVITY_NO_LONGER_ADMITS", "CLOCK_JUMP_DETECTED", "RUNTIME_RETIRED"})
    void endedAction_whenPlannedRunIsStoppedExternally_carriesReasonAndSerialWithoutRecipient(ExecutionEndingReason reason) {
        // Arrange
        this.installPlanned(new FakeAction(), new RecordingOccurrence(this.state));

        // Act
        ForegroundRunEnding ending = this.state.stopInstalledRun(reason, null, START_GAME_TIME, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertPlannedFacts(ending.endedAction());
    }

    @Test
    void endedAction_whenPlannedPreconditionsFail_carriesReasonAndSerialWithoutRecipient() {
        // Arrange
        FakeAction action = new FakeAction();
        action.preconditionsMet = false;

        // Act
        ForegroundActionInstallResult result = this.installPlanned(action, new RecordingOccurrence(this.state));

        // Assert
        assertPlannedFacts(result.endedAction());
    }

    @Test
    void endedAction_whenPlannedPreconditionsThrow_carriesReasonAndSerialWithoutRecipient() {
        // Arrange
        FakeAction action = new FakeAction();
        action.preconditionsFailure = new IllegalStateException("preconditions failed");

        // Act
        ForegroundActionInstallResult result = this.installPlanned(action, new RecordingOccurrence(this.state));

        // Assert
        assertPlannedFacts(result.endedAction());
    }

    @Test
    void endedAction_whenPlannedStartThrows_carriesReasonAndSerialWithoutRecipient() {
        // Arrange
        FakeAction action = new FakeAction();
        action.startFailure = new IllegalStateException("start failed");

        // Act
        ForegroundActionInstallResult result = this.installPlanned(action, new RecordingOccurrence(this.state));

        // Assert
        assertPlannedFacts(result.endedAction());
    }

    @Test
    void endedAction_whenPlannedKeyIsMissingFromCatalog_carriesReasonAndSerialWithoutRecipient() {
        // Act
        ForegroundActionInstallResult result = this.state.rejectMissingCatalogBehavior(
                this.plannedProposal(new RecordingOccurrence(this.state)), START_GAME_TIME, START_CIVIL);

        // Assert
        assertPlannedFacts(result.endedAction());
    }

    @Test
    void endedAction_whenSituationalIntentionRunEnds_carriesItsReasonAndNoSerialOrRecipient() {
        // Arrange
        FakeAction action = new FakeAction();
        action.finished = true;
        this.state.tryInstall(RUN_ID, this.situationalProposal(SituationalTier.OPPORTUNISTIC, REASON), action,
                RUN_CEILING, null, START_GAME_TIME, START_CIVIL);

        // Act
        ForegroundRunEnding ending = this.state.advance(START_GAME_TIME + 1, START_CIVIL);

        // Assert
        assertNotNull(ending);
        assertSituationalFacts(ending.endedAction(), REASON);
    }

    @Test
    void endedAction_whenSituationalStartThrows_carriesItsReasonAndNoSerialOrRecipient() {
        // Arrange
        FakeAction action = new FakeAction();
        action.startFailure = new IllegalStateException("start failed");

        // Act
        ForegroundActionInstallResult result = this.state.tryInstall(RUN_ID,
                this.situationalProposal(SituationalTier.REACTIVE, REASON), action, RUN_CEILING, null,
                START_GAME_TIME, START_CIVIL);

        // Assert
        assertSituationalFacts(result.endedAction(), REASON);
    }

    @Test
    void endedAction_whenSituationalRunIsDisplaced_carriesTheOutgoingRunsFacts() {
        // Arrange
        this.state.tryInstall(RUN_ID, this.situationalProposal(SituationalTier.OPPORTUNISTIC, REASON), new FakeAction(),
                RUN_CEILING, null, START_GAME_TIME, START_CIVIL);

        // Act
        this.displaceWith(new FakeAction(), SituationalTier.EMERGENCY);

        // Assert
        EndedAction displaced = this.replacedRunEndings.getFirst().endedAction();
        assertSituationalFacts(displaced, REASON);
        assertEquals(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION, displaced.outcome().endingReason());
    }

    // ---- helpers ----

    private static void assertPlannedFacts(@Nullable EndedAction endedAction) {
        assertNotNull(endedAction);
        assertEquals(REASON, endedAction.reason());
        assertEquals(INSTALLATION_SERIAL, endedAction.installationSerial());
        assertNull(endedAction.recipient());
    }

    private static void assertSituationalFacts(@Nullable EndedAction endedAction, String expectedReason) {
        assertNotNull(endedAction);
        assertEquals(expectedReason, endedAction.reason());
        assertEquals(EndedAction.NO_INSTALLATION_SERIAL, endedAction.installationSerial());
        assertNull(endedAction.recipient());
    }

    private ForegroundActionProposal situationalProposal(SituationalTier tier, String reason) {
        return new ForegroundActionProposal.SituationalCatalog(rule(tier),
                new BehaviorInvocation(KEY, reason, InvocationArguments.NONE), null);
    }

    private ForegroundActionInstallResult install(FakeAction action, boolean planned) {
        return planned
                ? this.installPlanned(action, new RecordingOccurrence(this.state))
                : this.installSituationalCatalog(action, SituationalTier.REACTIVE);
    }

    private long markTime(BehaviorKey key, CadenceFactKind kind) {
        CadenceMark mark = this.cadenceFacts.latest(key, kind);
        assertNotNull(mark, "Expected a " + kind + " mark for " + key);
        return mark.gameTime();
    }

    private ForegroundActionInstallResult installPlanned(FakeAction action, RecordingOccurrence occurrence) {
        return this.state.tryInstall(RUN_ID, this.plannedProposal(occurrence), action, RUN_CEILING, null, START_GAME_TIME,
                START_CIVIL);
    }

    private ForegroundActionInstallResult installPlannedWithCap(FakeAction action, CivilDateTime cap) {
        return this.state.tryInstall(RUN_ID, this.plannedProposal(new RecordingOccurrence(this.state)), action,
                RUN_CEILING, cap, START_GAME_TIME, START_CIVIL);
    }

    private ForegroundActionInstallResult installSituationalCatalog(FakeAction action, SituationalTier tier) {
        return this.state.tryInstall(RUN_ID, this.situationalProposal(tier), action, RUN_CEILING, null, START_GAME_TIME,
                START_CIVIL);
    }

    private ForegroundActionInstallResult displaceWith(FakeAction candidate, SituationalTier tier) {
        return this.state.tryReplace(RUN_ID, displacingProposal(tier), candidate, RUN_CEILING, null, START_GAME_TIME,
                START_CIVIL, this.replacedRunEndings::add);
    }

    private static ForegroundActionProposal displacingProposal(SituationalTier tier) {
        return new ForegroundActionProposal.SituationalCatalog(rule(tier),
                new BehaviorInvocation(OTHER_KEY, "", InvocationArguments.NONE), null);
    }

    private static SituationalRule rule(SituationalTier tier) {
        return new FakeSituationalRule(tier);
    }

    private ForegroundActionProposal plannedProposal(RecordingOccurrence occurrence) {
        return new ForegroundActionProposal.Planned(invocation(), ExecutionOrigin.PLANNED_BLOCK_ACTION, occurrence, INSTALLATION_SERIAL);
    }

    private ForegroundActionProposal situationalProposal(SituationalTier tier) {
        return new ForegroundActionProposal.SituationalCatalog(rule(tier), invocation(), null);
    }

    private static BehaviorInvocation invocation() {
        return new BehaviorInvocation(KEY, REASON, InvocationArguments.NONE);
    }

    private void assertSingleFailedStartOutcome(ForegroundActionInstallResult result,
                                                RecordingOccurrence occurrence,
                                                ExecutionEndingReason expectedReason) {
        ExecutionOutcome outcome = result.endedAction().outcome();
        assertNotNull(outcome);
        assertEquals(expectedReason, outcome.endingReason());
        assertEquals(KEY, outcome.behaviorKey());
        assertEquals(ExecutionOrigin.PLANNED_BLOCK_ACTION, outcome.origin());
        assertNull(outcome.situationalTier());
        assertNull(outcome.startedAt());
        assertEquals(START_CIVIL, outcome.endedAt());
        assertEquals(List.of(outcome), occurrence.reported);
        assertFalse(this.state.hasInstalledRun());
    }

    private static final class FakeAction implements ForegroundAction {

        boolean preconditionsMet = true;
        boolean finished;
        boolean interruptible = true;
        Set<BehaviorChannel> channels = Set.of();
        @Nullable
        RuntimeException preconditionsFailure;
        @Nullable
        RuntimeException startFailure;
        @Nullable
        RuntimeException tickFailure;
        @Nullable
        RuntimeException stopFailure;
        String id = "fake";
        double hungerModifier = 1.0;
        @Nullable
        List<String> events;
        boolean effectReportPending;
        boolean failedAttemptReportPending;
        @Nullable
        Runnable duringStart;
        @Nullable
        Runnable duringAdvance;
        @Nullable
        Runnable duringStop;
        int starts;
        int ticks;
        int stops;

        @Override
        public boolean checkPreconditions() {
            if (this.preconditionsFailure != null) {
                throw this.preconditionsFailure;
            }
            return this.preconditionsMet;
        }

        @Override
        public void start() {
            if (this.duringStart != null) {
                this.duringStart.run();
            }
            if (this.startFailure != null) {
                throw this.startFailure;
            }
            this.starts++;
            this.record(":start");
        }

        @Override
        public void advanceOneTick() {
            this.ticks++;
            if (this.duringAdvance != null) {
                this.duringAdvance.run();
            }
            if (this.tickFailure != null) {
                throw this.tickFailure;
            }
        }

        @Override
        public void stop() {
            this.stops++;
            this.record(":stop");
            if (this.duringStop != null) {
                this.duringStop.run();
            }
            if (this.stopFailure != null) {
                throw this.stopFailure;
            }
        }

        @Override
        public boolean hasFinished() {
            return this.finished;
        }

        @Override
        public Set<BehaviorChannel> occupiedChannels() {
            return this.channels;
        }

        @Override
        public BehaviorDisplayMetadata displayInfo() {
            return DISPLAY_INFO;
        }

        @Override
        public BehaviorCategory category() {
            return BehaviorCategory.WORK;
        }

        @Override
        public boolean isInterruptible() {
            return this.interruptible;
        }

        @Override
        public double hungerDrainModifier() {
            return this.hungerModifier;
        }

        @Override
        public boolean takeEffectCommittedReport() {
            boolean reported = this.effectReportPending;
            this.effectReportPending = false;
            return reported;
        }

        @Override
        public boolean takeFailedAttemptReport() {
            boolean reported = this.failedAttemptReportPending;
            this.failedAttemptReportPending = false;
            return reported;
        }

        @Override
        public String diagnosticId() {
            return this.id;
        }

        private void record(String event) {
            if (this.events != null) {
                this.events.add(this.id + event);
            }
        }

    }

    private static final class RecordingOccurrence implements PlannedOccurrence {

        int started;
        final List<Long> startedGameTimes = new ArrayList<>();
        final List<CivilDateTime> reportedCivilStartTimes = new ArrayList<>();
        final List<Long> endedGameTimes = new ArrayList<>();
        final List<ExecutionOutcome> reported = new ArrayList<>();
        final List<Boolean> runInstalledWhenTold = new ArrayList<>();
        private final ForegroundActionExecutionState observedState;

        RecordingOccurrence(ForegroundActionExecutionState observedState) {
            this.observedState = observedState;
        }

        @Override
        public void reportAttemptStarted(long gameTime, CivilDateTime startedAt) {
            this.started++;
            this.startedGameTimes.add(gameTime);
            this.reportedCivilStartTimes.add(startedAt);
        }

        @Override
        public void reportAttemptEnded(ExecutionOutcome outcome, long gameTime) {
            this.endedGameTimes.add(gameTime);
            this.runInstalledWhenTold.add(this.observedState.hasInstalledRun());
            this.reported.add(outcome);
        }

    }

}
