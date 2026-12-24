package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.agenda.AgendaConfig;
import dev.breezes.settlements.application.ai.agenda.AgendaExecutionState;
import dev.breezes.settlements.application.ai.agenda.FixedDurationBehaviorCatalog;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutionState;
import dev.breezes.settlements.application.ai.execution.ForegroundActionExecutor;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.application.ai.execution.InstalledRunFixtures;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceGate;
import dev.breezes.settlements.application.ai.situational.FakeIntentionSituationalRule;
import dev.breezes.settlements.application.ai.situational.IntentionSituationalRule;
import dev.breezes.settlements.application.ai.situational.SituationalIntentionRules;
import dev.breezes.settlements.application.ai.situational.SituationalIntentionState;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.Chronotype;
import dev.breezes.settlements.domain.ai.planning.DatedSleepSchedule;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningArrival;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.ai.schedule.IWeekCycleProvider;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.ai.schedule.ScheduleProfile;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.genetics.Gene;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.genetics.GeneticsProfile;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.domain.world.WorldCalendar;
import net.minecraft.core.RegistryAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.PLANNED_DAY;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.blockAt;
import static dev.breezes.settlements.application.ai.situational.SituationalIntentionStateTestSupport.adoptedInvocations;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DailyPlanningLifecycleTest {

    private static final long DAY = PLANNED_DAY;
    private static final long NEXT_DAY = DAY + 1;
    private static final long GAME_TIME = 1_000L;
    private static final long INTO_THE_DAY = 5_000L;
    private static final VillagerProfessionKey PROFESSION = VillagerProfessionKey.FARMER;
    private static final ScheduleProfile PROFILE = ScheduleProfile.defaultFor(PROFESSION);
    private static final GeneticsProfile GENETICS = new GeneticsProfile(Map.of(GeneType.WILL, new Gene(0.5)));
    private static final UUID VILLAGER_ID = new UUID(0L, 1L);
    private static final long RETRY_NANOS = DailyPlanningLifecycle.RETRY_INTERVAL.toNanos();
    private static final long SETTLE_NANOS = DailyPlanningState.SIS_REQUEST_SETTLE_DELAY.toNanos();

    private final IWeekCycleProvider weekCycle = day -> day == this.restDay() ? PlanDayType.REST_DAY : PlanDayType.WORK_DAY;
    // Requests the ticks have marked in flight and not yet failed through flushQueuedRequests
    private final List<DuePlanRequest> dueRequests = new ArrayList<>();
    private DailyPlanningLifecycle lifecycle = this.newLifecycle(false);
    private final DailyPlanningState planning = new DailyPlanningState();
    private final AgendaExecutionState agenda = new AgendaExecutionState(new Random(1));
    private final SituationalIntentionState intentions = new SituationalIntentionState();
    private final ForegroundActionExecutionState foreground = InstalledRunFixtures.newState();
    private long restDayNumber = Long.MIN_VALUE;
    private final Random random = new Random(3);
    private final long gameTime = GAME_TIME;
    // Starts near the overflow point so a wait that spans it is exercised too
    private long wallClockNanos = Long.MAX_VALUE - RETRY_NANOS;

    // ---- the heuristic day ----

    @ParameterizedTest
    @EnumSource(PlanDayType.class)
    void firstTick_adoptsTheHeuristicDayForTheClocksDay_withTheBaselineWakeOfTheDaysType(PlanDayType dayType) {
        // Arrange
        this.restDayNumber = dayType == PlanDayType.REST_DAY ? DAY : Long.MIN_VALUE;

        // Act
        this.tick(at(TimeOfDay.AT_10_00));

        // Assert
        PlanningBundle adopted = this.planning.getAdoptedBundle();
        assertNotNull(adopted);
        assertEquals(DAY, adopted.calendarDay());
        assertEquals(PlanAuthor.HEURISTIC, adopted.author());
        assertEquals(PROFILE.nominalWake(dayType), adopted.sleepSchedule().nominalWake());
        assertTrue(this.agenda.hasInstalledAgenda());
    }

    @Test
    void firstTick_adoptsAHeuristicDayWithAValidBedtimeTheOffsetAndAuthoredBlocks() {
        // Act
        this.tick(at(TimeOfDay.AT_10_00));

        // Assert
        PlanningBundle adopted = this.planning.getAdoptedBundle();
        DaySleepSchedule schedule = adopted.sleepSchedule();
        assertTrue(CivilTimeOfDay.of(schedule.nominalBedtime()).isAfter(CivilTimeOfDay.of(schedule.nominalWake())));
        assertEquals(GameTicks.of(Chronotype.forVillager(VILLAGER_ID).wakeSleepOffsetTicks()), schedule.wakeSleepOffset());
        assertFalse(adopted.agenda().isEmpty());
        assertFalse(adopted.situationalIntentions().isEmpty());
    }

    @Test
    void firstTick_adoptsAHeuristicDayWhoseNextWakeIsTheBaselineOfTomorrowsDayType() {
        // Arrange
        this.restDayNumber = NEXT_DAY;

        // Act
        this.tick(at(TimeOfDay.AT_10_00));

        // Assert
        assertEquals(PROFILE.nominalWake(PlanDayType.REST_DAY),
                this.planning.getAdoptedBundle().sleepSchedule().nominalNextWake());
    }

    @Test
    void firstTick_withANonZeroChronotypeOffset_installsTheAgendaOverTheExactWakingWindow() {
        // Arrange
        assertNotEquals(0, Chronotype.forVillager(VILLAGER_ID).wakeSleepOffsetTicks(), "the seed must give a shifted routine");

        // Act
        this.tick(at(TimeOfDay.AT_10_00));

        // Assert
        long exactWake = this.planning.getAdoptedBundle().datedWake().dayTime();
        assertFalse(this.agenda.isWithinWakingWindow(exactWake - 1));
        assertTrue(this.agenda.isWithinWakingWindow(exactWake));
    }

    @Test
    void midnight_whenTheAdoptedBundleCommittedALateWake_adoptsAHeuristicDayWithThatWakeAndALaterBedtime() {
        // Arrange — the day's authored result commits tomorrow's wake to 22:00
        this.tick(at(TimeOfDay.AT_10_00));
        this.planning.deliver(this.deliveredCommittingNextWake(this.currentGeneration(), PlanAuthor.SIS, DAY, TimeOfDay.AT_22_00));
        this.tick(at(TimeOfDay.AT_10_00) + 1);

        // Act
        this.tick(midnightOf(NEXT_DAY));

        // Assert
        DaySleepSchedule schedule = this.planning.getAdoptedBundle().sleepSchedule();
        assertEquals(PlanAuthor.HEURISTIC, this.planning.getAdoptedBundle().author());
        assertEquals(TimeOfDay.AT_22_00, schedule.nominalWake());
        assertTrue(CivilTimeOfDay.of(schedule.nominalBedtime()).isAfter(CivilTimeOfDay.of(schedule.nominalWake())));
        assertFalse(this.planning.getAdoptedBundle().agenda().isEmpty());
    }

    // ---- midnight ----

    @Test
    void midnight_withASisResultStagedOverTheHeuristicDay_adoptsTheSisResultInOneInstallation() {
        // Arrange
        AgendaExecutionState spiedAgenda = spy(this.agenda);
        this.tick(spiedAgenda, at(TimeOfDay.AT_10_00));
        this.endTheDay(spiedAgenda);
        PlanningGeneration tomorrowsGeneration = this.requestTomorrow(spiedAgenda);
        PlanningBundle staged = this.bundle(tomorrowsGeneration, PlanAuthor.SIS, NEXT_DAY,
                this.planning.committedNominalWakeFor(NEXT_DAY).orElseThrow(), TimeOfDay.AT_07_00);
        this.planning.deliver(new PlanningArrival.Delivered(staged));
        this.tick(spiedAgenda, at(TimeOfDay.AT_23_00));

        // Act
        this.tick(spiedAgenda, midnightOf(NEXT_DAY));

        // Assert
        assertSame(staged, this.planning.getAdoptedBundle());
        verify(spiedAgenda, times(1)).install(argThat(installed -> installed.calendarDay() == NEXT_DAY),
                any(), any(), any(), anyLong(), anyLong());
    }

    @Test
    void midnight_withAResultArrivingOnTheMidnightTick_installsItOnceWithoutAdoptingTheHeuristicDayFirst() {
        // Arrange
        AgendaExecutionState spiedAgenda = spy(this.agenda);
        this.tick(spiedAgenda, at(TimeOfDay.AT_10_00));
        this.endTheDay(spiedAgenda);
        PlanningGeneration tomorrowsGeneration = this.requestTomorrow(spiedAgenda);
        PlanningBundle arriving = this.bundle(tomorrowsGeneration, PlanAuthor.SIS, NEXT_DAY,
                this.planning.committedNominalWakeFor(NEXT_DAY).orElseThrow(), TimeOfDay.AT_07_00);
        this.planning.deliver(new PlanningArrival.Delivered(arriving));

        // Act
        this.tick(spiedAgenda, midnightOf(NEXT_DAY));

        // Assert
        assertSame(arriving, this.planning.getAdoptedBundle());
        verify(spiedAgenda, times(1)).install(argThat(installed -> installed.calendarDay() == NEXT_DAY),
                any(), any(), any(), anyLong(), anyLong());
    }

    @Test
    void midnight_promotesTheHeuristicDayStagedAtDayEnd_withTheCommittedWake() {
        // Arrange
        this.tick(at(TimeOfDay.AT_10_00));
        TimeOfDay committedWake = this.planning.getAdoptedBundle().sleepSchedule().nominalNextWake();
        this.endTheDay(this.agenda);
        PlanningGeneration tomorrowsGeneration = this.requestTomorrow(this.agenda);

        // Act
        this.tick(midnightOf(NEXT_DAY));

        // Assert
        PlanningBundle adopted = this.planning.getAdoptedBundle();
        assertEquals(NEXT_DAY, adopted.calendarDay());
        assertEquals(PlanAuthor.HEURISTIC, adopted.author());
        assertEquals(committedWake, adopted.sleepSchedule().nominalWake());
        assertEquals(tomorrowsGeneration, adopted.generation());
        assertFalse(adopted.agenda().isEmpty());
    }

    @Test
    void dayEndRequest_isAnsweredAtOnce_soPromotionFindsAStagedResult() {
        // Arrange
        this.tick(at(TimeOfDay.AT_10_00));
        this.endTheDay(this.agenda);
        this.requestTomorrow(this.agenda);

        // Act
        DailyPlanningState.PromotionOutcome outcome = this.planning.promoteNextDay(NEXT_DAY);

        // Assert
        assertEquals(DailyPlanningState.PromotionOutcome.PROMOTED_WITH_STAGED_RESULT, outcome);
    }

    // ---- clock jumps ----

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void forwardJumpWithinTheDay_keepsTheAdoptedBundleAndItsGeneration(boolean tomorrowIsStaged) {
        // Arrange
        this.adoptToday(tomorrowIsStaged);
        PlanningBundle adoptedBefore = this.planning.getAdoptedBundle();
        PlanningGeneration generationBefore = this.currentGeneration();

        // Act
        this.tick(at(TimeOfDay.AT_23_00));

        // Assert
        assertSame(adoptedBefore, this.planning.getAdoptedBundle());
        assertEquals(generationBefore, this.currentGeneration());
        assertEquals(tomorrowIsStaged, this.planning.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void forwardJumpIntoTheStagedDay_adoptsTheStagedResult() {
        // Arrange
        this.adoptToday(true);
        PlanningGeneration tomorrowsGeneration = new PlanningGeneration(this.currentGeneration().sequence() + 1);
        PlanningBundle staged = this.bundle(tomorrowsGeneration, PlanAuthor.SIS, NEXT_DAY,
                this.planning.committedNominalWakeFor(NEXT_DAY).orElseThrow(), TimeOfDay.AT_07_00);
        this.planning.deliver(new PlanningArrival.Delivered(staged));
        this.tick(at(TimeOfDay.AT_23_00));

        // Act
        this.tick(midnightOf(NEXT_DAY) + INTO_THE_DAY);

        // Assert
        assertSame(staged, this.planning.getAdoptedBundle());
    }

    @Test
    void forwardJumpIntoTheNextDay_regeneratesTheDay_whenNothingIsStaged() {
        // Arrange
        this.adoptToday(false);
        PlanningGeneration generationBefore = this.currentGeneration();

        // Act
        this.tick(midnightOf(NEXT_DAY) + INTO_THE_DAY);

        // Assert
        assertEquals(NEXT_DAY, this.planning.getAdoptedBundle().calendarDay());
        assertTrue(this.currentGeneration().sequence() > generationBefore.sequence());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void forwardJumpPastTheStagedDay_regeneratesTheLandingDay(boolean tomorrowIsStaged) {
        // Arrange
        this.adoptToday(tomorrowIsStaged);
        long landingDay = DAY + 3;

        // Act
        this.tick(midnightOf(landingDay) + INTO_THE_DAY);

        // Assert
        assertEquals(landingDay, this.planning.getAdoptedBundle().calendarDay());
        assertEquals(PlanAuthor.HEURISTIC, this.planning.getAdoptedBundle().author());
        assertFalse(this.planning.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void forwardJumpPastTheStagedDay_leavesALateResultForTheSkippedDayStale() {
        // Arrange — the late result answers the skipped day's request exactly, so only the jump can make it stale
        this.adoptToday(true);
        PlanningGeneration skippedDaysGeneration = new PlanningGeneration(this.currentGeneration().sequence() + 1);
        TimeOfDay skippedDaysWake = this.planning.committedNominalWakeFor(NEXT_DAY).orElseThrow();
        long landingDay = DAY + 3;
        this.tick(midnightOf(landingDay) + INTO_THE_DAY);
        PlanningArrival lateResult = new PlanningArrival.Delivered(this.bundle(skippedDaysGeneration, PlanAuthor.SIS,
                NEXT_DAY, skippedDaysWake, TimeOfDay.AT_07_00));

        // Act
        DailyPlanningState.ArrivalDecision decision = this.planning.accept(lateResult, landingDay);

        // Assert
        assertEquals(DailyPlanningState.ArrivalDecision.IGNORED_STALE, decision);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void backwardJumpWithinTheDay_keepsTheAdoptedBundleAndItsGeneration(boolean tomorrowIsStaged) {
        // Arrange
        this.adoptToday(tomorrowIsStaged);
        PlanningBundle adoptedBefore = this.planning.getAdoptedBundle();
        PlanningGeneration generationBefore = this.currentGeneration();

        // Act
        this.tick(at(TimeOfDay.AT_07_00));

        // Assert
        assertSame(adoptedBefore, this.planning.getAdoptedBundle());
        assertEquals(generationBefore, this.currentGeneration());
        assertEquals(tomorrowIsStaged, this.planning.hasNextDayRequest(NEXT_DAY));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void backwardJumpIntoAnotherDay_regeneratesThatDay_andDiscardsTheRewoundNextDay(boolean tomorrowIsStaged) {
        // Arrange
        this.adoptToday(tomorrowIsStaged);
        long landingDay = DAY - 3;

        // Act
        this.tick(midnightOf(landingDay) + INTO_THE_DAY);

        // Assert
        assertEquals(landingDay, this.planning.getAdoptedBundle().calendarDay());
        assertEquals(PlanAuthor.HEURISTIC, this.planning.getAdoptedBundle().author());
        assertFalse(this.planning.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void backwardJumpIntoAnotherDay_leavesALateResultForTheRewoundNextDayStale() {
        // Arrange — the late result answers the rewound day's request exactly, so only the jump can make it stale
        this.adoptToday(true);
        PlanningGeneration rewoundNextDaysGeneration = new PlanningGeneration(this.currentGeneration().sequence() + 1);
        TimeOfDay rewoundNextDaysWake = this.planning.committedNominalWakeFor(NEXT_DAY).orElseThrow();
        long landingDay = DAY - 3;
        this.tick(midnightOf(landingDay) + INTO_THE_DAY);
        PlanningArrival lateResult = new PlanningArrival.Delivered(this.bundle(rewoundNextDaysGeneration, PlanAuthor.SIS,
                NEXT_DAY, rewoundNextDaysWake, TimeOfDay.AT_07_00));

        // Act
        DailyPlanningState.ArrivalDecision decision = this.planning.accept(lateResult, landingDay);

        // Assert
        assertEquals(DailyPlanningState.ArrivalDecision.IGNORED_STALE, decision);
    }

    // ---- same-day replacement ----

    @Test
    void sameDayResult_replacesTheAdoptedBundleAtOnce() {
        // Arrange
        this.tick(at(TimeOfDay.AT_10_00));
        PlanningBundle replacement = this.bundle(this.currentGeneration(), PlanAuthor.SIS, DAY,
                this.planning.currentDayNominalWake(), TimeOfDay.AT_07_00, blockAt(TimeOfDay.AT_14_00).build());
        this.planning.deliver(new PlanningArrival.Delivered(replacement));

        // Act
        this.tick(at(TimeOfDay.AT_10_00) + 1);

        // Assert
        assertSame(replacement, this.planning.getAdoptedBundle());
    }

    @Test
    void sameDayResultWithNoBlocks_isAdopted() {
        // Arrange
        this.tick(at(TimeOfDay.AT_10_00));
        PlanningBundle emptied = this.bundle(this.currentGeneration(), PlanAuthor.SIS, DAY,
                this.planning.currentDayNominalWake(), TimeOfDay.AT_07_00);
        this.planning.deliver(new PlanningArrival.Delivered(emptied));

        // Act
        this.tick(at(TimeOfDay.AT_10_00) + 1);

        // Assert
        assertSame(emptied, this.planning.getAdoptedBundle());
    }

    @Test
    void sameDayResultWithNoIntentions_clearsTheAdoptedListAndKeepsTheInstalledRun() {
        // Arrange
        long startTime = at(TimeOfDay.AT_10_00);
        this.tick(startTime);
        BehaviorInvocation outgoingInvocation = this.planning.getAdoptedBundle().situationalIntentions().getFirst();
        assertTrue(adoptedInvocations(this.intentions).contains(outgoingInvocation));
        var outgoingRule = new FakeIntentionSituationalRule(outgoingInvocation.behaviorKey(), SituationalTier.OPPORTUNISTIC,
                ClockTicks.ONE);
        var outgoingProposal = new ForegroundActionProposal.SituationalCatalog(outgoingRule, outgoingInvocation, null);
        InstalledRunFixtures.installSituationalRun(this.foreground, outgoingProposal, startTime);
        PlanningBundle replacement = this.bundle(this.currentGeneration(), PlanAuthor.SIS, DAY,
                this.planning.currentDayNominalWake(), TimeOfDay.AT_07_00, blockAt(TimeOfDay.AT_14_00).build());
        this.planning.deliver(new PlanningArrival.Delivered(replacement));

        // Act
        this.tick(startTime + 1);

        // Assert
        assertTrue(adoptedInvocations(this.intentions).isEmpty());
        assertNotNull(this.foreground.installedRun());
        assertSame(outgoingProposal, this.foreground.installedRun().getProposal());
    }

    @Test
    void sameDayResultWithAnUnsupportedIntention_preservesTheAgendaIntentionsAndRunCap() {
        // Arrange
        long startTime = at(TimeOfDay.AT_10_00);
        long installedRunCap = at(TimeOfDay.AT_14_00);
        this.tick(startTime);
        PlanningBundle installedBundle = this.planning.getAdoptedBundle();
        CivilDateTime installedAgendaCap = this.agenda.ordinaryRunCapStartingAt(startTime);
        List<BehaviorInvocation> installedIntentions = adoptedInvocations(this.intentions);
        InstalledRunFixtures.installPlannedRun(this.foreground, startTime, new CivilDateTime(installedRunCap));

        BehaviorInvocation supported = new BehaviorInvocation(installedIntentions.getFirst().behaviorKey(),
                "A new reason to act", InvocationArguments.NONE);
        BehaviorInvocation unsupported = new BehaviorInvocation(BehaviorKey.HARVEST_RIPE_CROPS, "Pick ripe crops",
                InvocationArguments.NONE);
        PlanningBundle replacement = PlanningBundle.builder()
                .generation(this.currentGeneration())
                .author(PlanAuthor.SIS)
                .calendarDay(DAY)
                .sleepSchedule(installedBundle.sleepSchedule())
                .agenda(List.of(blockAt(TimeOfDay.AT_12_00).build()))
                .situationalIntentions(List.of(supported, unsupported))
                .build();
        this.planning.deliver(new PlanningArrival.Delivered(replacement));

        // Act
        assertThrows(IllegalStateException.class, () -> this.tick(startTime + 1));

        // Assert
        assertEquals(installedAgendaCap, this.agenda.ordinaryRunCapStartingAt(startTime));
        assertEquals(installedIntentions, adoptedInvocations(this.intentions));
        assertNull(InstalledRunFixtures.endingReasonAt(this.foreground, installedRunCap - 1));
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED,
                InstalledRunFixtures.endingReasonAt(this.foreground, installedRunCap));
    }

    @Test
    void sameDayResult_shortensTheInstalledRunsCapToANewStrictBlock_countedFromTheRunsStart() {
        // Arrange — a run began at 10:00, and a replacement with a strict noon block is adopted at 12:10
        this.tick(at(TimeOfDay.AT_10_00));
        InstalledRunFixtures.installPlannedRun(this.foreground, at(TimeOfDay.AT_10_00), null);
        this.planning.deliver(this.deliveredWithBlocks(this.currentGeneration(), PlanAuthor.SIS, DAY,
                this.planning.currentDayNominalWake(), blockAt(TimeOfDay.AT_12_00).build(), blockAt(TimeOfDay.AT_14_00).build()));

        // Act
        this.tick(at(TimeOfDay.AT_12_00) + 170);

        // Assert
        assertNull(InstalledRunFixtures.endingReasonAt(this.foreground, at(TimeOfDay.AT_12_00) - 1));
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED,
                InstalledRunFixtures.endingReasonAt(this.foreground, at(TimeOfDay.AT_12_00)));
    }

    @Test
    void sameDayResult_neverMovesTheRetainedCapLater() {
        // Arrange — the run holds a 12:00 cap, and the replacement's first anchor after its start is 14:00
        this.tick(at(TimeOfDay.AT_10_00));
        InstalledRunFixtures.installPlannedRun(this.foreground, at(TimeOfDay.AT_10_00),
                new CivilDateTime(at(TimeOfDay.AT_12_00)));
        this.planning.deliver(this.deliveredWithBlocks(this.currentGeneration(), PlanAuthor.SIS, DAY,
                this.planning.currentDayNominalWake(), blockAt(TimeOfDay.AT_14_00).build()));

        // Act
        this.tick(at(TimeOfDay.AT_10_00) + 1);

        // Assert
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED,
                InstalledRunFixtures.endingReasonAt(this.foreground, at(TimeOfDay.AT_12_00)));
    }

    @Test
    void sameDayResult_leavesAnExemptTierRunUncapped() {
        // Arrange
        this.tick(at(TimeOfDay.AT_10_00));
        InstalledRunFixtures.installSituationalRun(this.foreground, SituationalTier.DUTY, at(TimeOfDay.AT_10_00));
        this.planning.deliver(this.deliveredWithBlocks(this.currentGeneration(), PlanAuthor.SIS, DAY,
                this.planning.currentDayNominalWake(), blockAt(TimeOfDay.AT_12_00).build()));

        // Act
        this.tick(at(TimeOfDay.AT_12_00) + 170);

        // Assert
        assertNull(InstalledRunFixtures.endingReasonAt(this.foreground, at(TimeOfDay.AT_12_00) + 1));
    }

    // ---- the end of the day ----

    @Test
    void tomorrowsGeneration_isNotIssuedOnTheBedtimeTickBeforeTheAdvance_andIsIssuedOnTheNext() {
        // Arrange
        this.tick(at(TimeOfDay.AT_10_00));
        long bedtime = this.planning.getAdoptedBundle().datedBedtime().dayTime();

        // Act
        this.tick(bedtime);
        boolean issuedOnTheBedtimeTick = this.planning.hasNextDayRequest(NEXT_DAY);
        this.advanceAgenda(this.agenda, bedtime);
        this.tick(bedtime + 1);

        // Assert
        assertFalse(issuedOnTheBedtimeTick);
        assertTrue(this.planning.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void tomorrowsGeneration_isIssuedAgainWithTheNewWake_whenAReplacementArrivesAfterTheDayIsOver() {
        // Arrange — tomorrow is requested against the heuristic day's commitment, then a result commits a different wake
        this.tick(at(TimeOfDay.AT_10_00));
        this.endTheDay(this.agenda);
        this.requestTomorrow(this.agenda);
        TimeOfDay changedWake = TimeOfDay.AT_09_30;
        this.planning.deliver(this.deliveredCommittingNextWake(this.currentGeneration(), PlanAuthor.SIS, DAY, changedWake));
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 1);
        assertFalse(this.planning.hasNextDayRequest(NEXT_DAY), "the request made against the old commitment is gone");
        long replacementBedtime = this.planning.getAdoptedBundle().datedBedtime().dayTime();

        // Act
        this.advanceAgenda(this.agenda, replacementBedtime);
        this.tick(replacementBedtime + 1);

        // Assert
        assertTrue(this.planning.hasNextDayRequest(NEXT_DAY));
        assertEquals(changedWake, this.planning.committedNominalWakeFor(NEXT_DAY).orElseThrow());
    }

    // ---- SIS requests ----

    @Test
    void requests_firstTickBeforeTheCutoff_queuesTheCurrentDay() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);

        // Act
        this.tick(at(TimeOfDay.AT_10_00));

        // Assert
        assertEquals(1, this.queuedRequests());
    }

    @Test
    void requests_afterTheCutoff_queueNothing() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);

        // Act
        this.tick(at(TimeOfDay.AT_14_00));
        this.tick(at(TimeOfDay.AT_14_00) + 1);

        // Assert
        assertEquals(0, this.queuedRequests());
    }

    @Test
    void requests_whileOneIsInFlight_queueNothingMore() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));

        // Act
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        this.tick(at(TimeOfDay.AT_10_00) + 2);

        // Assert
        assertEquals(1, this.queuedRequests());
    }

    @Test
    void requests_afterAFailure_waitTheRetryIntervalAndThenQueueTheDayAgain() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        long failureTime = this.wallClockNanos + 1;

        // Act
        this.wallClockNanos = failureTime;
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        int queuedWhenTheFailureIsAccepted = this.queuedRequests();
        this.wallClockNanos = failureTime + RETRY_NANOS - 1;
        this.tick(at(TimeOfDay.AT_10_00) + 2);
        int queuedJustBeforeTheWaitEnds = this.queuedRequests();
        this.wallClockNanos = failureTime + RETRY_NANOS;
        this.tick(at(TimeOfDay.AT_10_00) + 3);

        // Assert
        assertEquals(0, queuedWhenTheFailureIsAccepted);
        assertEquals(0, queuedJustBeforeTheWaitEnds);
        assertEquals(1, this.queuedRequests());
    }

    @Test
    void requests_afterAFailure_stopOnceTheCutoffHasPassedEvenWhenTheWaitIsOver() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        this.tick(at(TimeOfDay.AT_10_00) + 1);

        // Act
        this.wallClockNanos += 10 * RETRY_NANOS;
        this.tick(at(TimeOfDay.AT_14_00));

        // Assert
        assertEquals(0, this.queuedRequests());
    }

    @Test
    void requests_onceTheSisResultIsAdopted_queueNothingMore() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        this.planning.pollArrival();
        this.planning.deliver(this.deliveredCommittingNextWake(this.currentGeneration(), PlanAuthor.SIS, DAY, TimeOfDay.AT_07_00));

        // Act
        this.wallClockNanos += 10 * RETRY_NANOS;
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        this.tick(at(TimeOfDay.AT_10_00) + 2);

        // Assert
        assertEquals(PlanAuthor.SIS, this.planning.getAdoptedBundle().author());
        assertEquals(0, this.queuedRequests());
    }

    @Test
    void requests_atTheDaysEnd_queueTomorrowOnce() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        this.endTheDay(this.agenda);

        // Act
        this.requestTomorrow(this.agenda);
        int queuedWhenTomorrowIsIssued = this.queuedRequests();
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 2);
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 3);

        // Assert
        assertEquals(1, queuedWhenTomorrowIsIssued);
        assertEquals(1, this.queuedRequests());
    }

    @Test
    void requests_afterTomorrowsRequestFailed_doNotAskForTomorrowAgainBeforeMidnight() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        this.endTheDay(this.agenda);
        this.requestTomorrow(this.agenda);
        this.flushQueuedRequests();

        // Act
        this.wallClockNanos += 10 * RETRY_NANOS;
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 2);
        this.wallClockNanos += 10 * RETRY_NANOS;
        this.tick(midnightOf(NEXT_DAY) - 1);

        // Assert
        assertEquals(0, this.queuedRequests());
    }

    @Test
    void requests_afterMidnight_askForTheNewDayOnceTomorrowsFailureWaitIsOver() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        this.endTheDay(this.agenda);
        this.requestTomorrow(this.agenda);
        this.flushQueuedRequests();
        this.wallClockNanos += 10 * RETRY_NANOS;
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 2);

        // Act
        this.wallClockNanos += 10 * RETRY_NANOS;
        this.tick(midnightOf(NEXT_DAY));

        // Assert
        assertEquals(NEXT_DAY, this.planning.getAdoptedBundle().calendarDay());
        assertEquals(1, this.queuedRequests());
    }

    @Test
    void requests_afterMidnight_stillWaitOutTomorrowsFailureWait() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        this.endTheDay(this.agenda);
        this.requestTomorrow(this.agenda);
        this.flushQueuedRequests();
        long failureTime = this.wallClockNanos + 1;
        this.wallClockNanos = failureTime;
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 2);

        // Act
        this.wallClockNanos = failureTime + RETRY_NANOS - 1;
        this.tick(midnightOf(NEXT_DAY));
        int queuedBeforeTheWaitEnds = this.queuedRequests();
        this.wallClockNanos = failureTime + RETRY_NANOS;
        this.tick(midnightOf(NEXT_DAY) + 1);

        // Assert
        assertEquals(0, queuedBeforeTheWaitEnds);
        assertEquals(1, this.queuedRequests());
    }

    @Test
    void requests_whenThePlanCapabilityIsOff_queueNothing() {
        // Arrange
        this.lifecycle = this.newLifecycle(false);

        // Act
        this.tick(at(TimeOfDay.AT_10_00));
        this.endTheDay(this.agenda);
        this.requestTomorrow(this.agenda);

        // Assert
        assertEquals(0, this.queuedRequests());
    }

    @Test
    void tick_withNothingDue_returnsTheSharedEmptyList() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));

        // Act
        List<DuePlanRequest> first = this.tickAndReturnDueRequests(at(TimeOfDay.AT_10_00) + 1);
        List<DuePlanRequest> second = this.tickAndReturnDueRequests(at(TimeOfDay.AT_10_00) + 2);

        // Assert
        assertTrue(first.isEmpty());
        assertSame(first, second);
    }

    @Test
    void tick_whenTheCurrentDayIsDue_returnsItsDayGenerationAndNominalWake() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);

        // Act
        List<DuePlanRequest> due = this.tickAndReturnDueRequests(at(TimeOfDay.AT_10_00));

        // Assert
        assertEquals(List.of(new DuePlanRequest(DAY, this.currentGeneration(), this.planning.currentDayNominalWake())), due);
    }

    @Test
    void requests_afterAJumpIntoAnotherDay_queueTheNewDayAtOnceEvenWhileTheOldRequestIsInFlight() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        long landingDay = DAY + 3;

        // Act
        this.tick(midnightOf(landingDay) + INTO_THE_DAY);

        // Assert
        assertEquals(2, this.queuedRequests());
    }

    @Test
    void requests_afterAJumpWhenBothRequestsFail_waitOutTheNewDaysFailureAndThenAskAgain() {
        // Arrange — the jump regenerates the day while the old day's request is still in flight
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        long landingDay = DAY + 3;
        this.tick(midnightOf(landingDay) + INTO_THE_DAY);
        this.flushQueuedRequests();

        // Act — the old day's failure is stale, and the new day's failure starts the wait
        this.tick(midnightOf(landingDay) + INTO_THE_DAY + 1);
        int queuedWhenTheFailuresAreAccepted = this.queuedRequests();
        this.wallClockNanos += RETRY_NANOS;
        this.tick(midnightOf(landingDay) + INTO_THE_DAY + 2);

        // Assert
        assertEquals(0, queuedWhenTheFailuresAreAccepted);
        assertEquals(1, this.queuedRequests());
    }

    // ---- the sleep schedule restored on load ----

    @Test
    void firstTick_withARestoredScheduleForTheClocksDay_keepsAVillagerLoadedAfterItsBedtimeAsleep() {
        // Arrange — the villager was saved asleep after a bedtime earlier than the heuristic's
        DaySleepSchedule saved = this.savedSchedule(TimeOfDay.AT_17_00, TimeOfDay.AT_04_00);
        assertTrue(CivilTimeOfDay.of(PROFILE.nominalBedtime()).isAfter(CivilTimeOfDay.of(TimeOfDay.AT_18_00)));
        this.planning.reset(this.wallClockNanos);
        this.planning.restoreSleepSchedule(new DatedSleepSchedule(DAY, saved));

        // Act
        this.tick(at(TimeOfDay.AT_18_00));

        // Assert
        PlanningBundle adopted = this.planning.getAdoptedBundle();
        assertEquals(PlanAuthor.HEURISTIC, adopted.author());
        assertEquals(DAY, adopted.calendarDay());
        assertEquals(saved, adopted.sleepSchedule());
        assertFalse(this.agenda.isWithinWakingWindow(at(TimeOfDay.AT_18_00)));
    }

    @Test
    void firstTick_afterMidnightWithYesterdaysScheduleRestored_wakesAtTheWakeItCommitted() {
        // Arrange — a wake no profile uses by default, so only the restored schedule can supply it
        TimeOfDay committedWake = TimeOfDay.AT_10_30;
        assertNotEquals(committedWake, PROFILE.nominalWake(PlanDayType.WORK_DAY));
        this.planning.restoreSleepSchedule(new DatedSleepSchedule(DAY, this.savedSchedule(TimeOfDay.AT_17_00, committedWake)));

        // Act
        this.tick(midnightOf(NEXT_DAY));

        // Assert
        PlanningBundle adopted = this.planning.getAdoptedBundle();
        assertEquals(NEXT_DAY, adopted.calendarDay());
        assertEquals(committedWake, adopted.sleepSchedule().nominalWake());
        assertEquals(PROFILE.nominalBedtime(), adopted.sleepSchedule().nominalBedtime());
    }

    @ParameterizedTest
    @ValueSource(longs = {DAY - 2, DAY + 1})
    void firstTick_withARestoredScheduleForAnUnrelatedDay_plansTheHeuristicSchedule(long savedDay) {
        // Arrange
        this.planning.restoreSleepSchedule(new DatedSleepSchedule(savedDay,
                this.savedSchedule(TimeOfDay.AT_17_00, TimeOfDay.AT_10_30)));

        // Act
        this.tick(at(TimeOfDay.AT_18_00));

        // Assert
        DaySleepSchedule schedule = this.planning.getAdoptedBundle().sleepSchedule();
        assertEquals(PROFILE.nominalWake(PlanDayType.WORK_DAY), schedule.nominalWake());
        assertEquals(PROFILE.nominalBedtime(), schedule.nominalBedtime());
    }

    @Test
    void requests_withARestoredSchedule_askForTheDayWithItsWake() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        DaySleepSchedule saved = this.savedSchedule(TimeOfDay.AT_17_00, TimeOfDay.AT_04_00);
        assertNotEquals(saved.nominalWake(), PROFILE.nominalWake(PlanDayType.WORK_DAY));
        this.planning.restoreSleepSchedule(new DatedSleepSchedule(DAY, saved));

        // Act
        this.tick(at(TimeOfDay.AT_10_00));

        // Assert
        assertEquals(1, this.queuedRequests());
        assertEquals(saved.nominalWake(), this.dueRequests.getFirst().nominalWake());
    }

    // ---- generations ----

    @Test
    void generations_keepIncreasing_acrossAResetOfThePlanningState() {
        // Arrange
        this.tick(at(TimeOfDay.AT_10_00));
        long beforeReset = this.currentGeneration().sequence();

        // Act
        this.planning.reset(0L);
        this.tick(at(TimeOfDay.AT_10_00) + 1);

        // Assert
        assertTrue(this.currentGeneration().sequence() > beforeReset);
    }

    // ---- the settle delay after a reset ----

    @Test
    void requests_afterAReset_adoptTheHeuristicDayAtOnceAndQueueTheDayOnlyOnceTheSettleDelayEnds() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        this.tick(at(TimeOfDay.AT_10_00));
        this.flushQueuedRequests();
        // Starts the delay shortly before the clock overflows, so the delay spans the overflow
        this.wallClockNanos = Long.MAX_VALUE - SETTLE_NANOS / 2;
        long resetTime = this.wallClockNanos;

        // Act
        this.planning.reset(resetTime);
        this.tick(at(TimeOfDay.AT_10_00) + 1);
        PlanningBundle adoptedWithoutDelay = this.planning.getAdoptedBundle();
        int queuedWhenReset = this.queuedRequests();
        this.wallClockNanos = resetTime + SETTLE_NANOS - 1;
        this.tick(at(TimeOfDay.AT_10_00) + 2);
        int queuedJustBeforeTheDelayEnds = this.queuedRequests();
        this.wallClockNanos = resetTime + SETTLE_NANOS;
        this.tick(at(TimeOfDay.AT_10_00) + 3);
        this.tick(at(TimeOfDay.AT_10_00) + 4);

        // Assert
        assertNotNull(adoptedWithoutDelay);
        assertEquals(PlanAuthor.HEURISTIC, adoptedWithoutDelay.author());
        assertEquals(0, queuedWhenReset);
        assertEquals(0, queuedJustBeforeTheDelayEnds);
        assertEquals(1, this.queuedRequests());
        assertEquals(DAY, this.dueRequests.getFirst().calendarDay());
    }

    @Test
    void requests_forAVillagerResetAtLoadIn_waitTheSettleDelayToo() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        long resetTime = this.wallClockNanos;
        this.planning.reset(resetTime);

        // Act
        this.tick(at(TimeOfDay.AT_10_00));
        int queuedOnTheFirstTick = this.queuedRequests();
        this.wallClockNanos = resetTime + SETTLE_NANOS;
        this.tick(at(TimeOfDay.AT_10_00) + 1);

        // Assert
        assertEquals(PlanAuthor.HEURISTIC, this.planning.getAdoptedBundle().author());
        assertEquals(0, queuedOnTheFirstTick);
        assertEquals(1, this.queuedRequests());
    }

    @Test
    void requests_forTomorrowCreatedDuringTheSettleDelay_areQueuedOnceWhenItEnds() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        long resetTime = this.wallClockNanos;
        this.planning.reset(resetTime);
        this.tick(at(TimeOfDay.AT_10_00));
        this.endTheDay(this.agenda);
        this.requestTomorrow(this.agenda);
        int queuedDuringTheDelay = this.queuedRequests();

        // Act
        this.wallClockNanos = resetTime + SETTLE_NANOS;
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 2);
        this.tick(this.planning.getAdoptedBundle().datedBedtime().dayTime() + 3);

        // Assert
        assertEquals(0, queuedDuringTheDelay);
        assertEquals(1, this.queuedRequests());
        assertEquals(NEXT_DAY, this.dueRequests.getFirst().calendarDay());
    }

    @Test
    void requests_forADayWhoseSettleDelayEndsAfterTheCutoff_areNeverQueued() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        long resetTime = this.wallClockNanos;
        this.planning.reset(resetTime);
        this.tick(at(TimeOfDay.AT_10_00));

        // Act
        this.wallClockNanos = resetTime + SETTLE_NANOS;
        this.tick(at(TimeOfDay.AT_14_00));

        // Assert
        assertEquals(PlanAuthor.HEURISTIC, this.planning.getAdoptedBundle().author());
        assertEquals(0, this.queuedRequests());
    }

    @Test
    void requests_forTomorrowPromotedAtMidnightDuringTheSettleDelay_areQueuedOnceAsTheCurrentDayWithTheSameGeneration() {
        // Arrange
        this.lifecycle = this.newLifecycle(true);
        long resetTime = this.wallClockNanos;
        this.planning.reset(resetTime);
        this.tick(at(TimeOfDay.AT_10_00));
        this.endTheDay(this.agenda);
        PlanningGeneration tomorrowsGeneration = this.requestTomorrow(this.agenda);
        this.tick(midnightOf(NEXT_DAY));
        int queuedAfterPromotionDuringTheDelay = this.queuedRequests();

        // Act
        this.wallClockNanos = resetTime + SETTLE_NANOS;
        this.tick(midnightOf(NEXT_DAY) + 1);
        this.tick(midnightOf(NEXT_DAY) + 2);

        // Assert
        assertEquals(NEXT_DAY, this.planning.getAdoptedBundle().calendarDay());
        assertEquals(0, queuedAfterPromotionDuringTheDelay);
        assertEquals(1, this.queuedRequests());
        assertEquals(NEXT_DAY, this.dueRequests.getFirst().calendarDay());
        assertEquals(tomorrowsGeneration, this.dueRequests.getFirst().generation());
    }

    @Test
    void generations_areIssuedFromOneCounterAcrossVillagers() {
        // Arrange
        DailyPlanningState otherPlanning = new DailyPlanningState();

        // Act
        this.tick(at(TimeOfDay.AT_10_00));
        this.lifecycle.tick(VILLAGER_ID, otherPlanning, new AgendaExecutionState(new Random(2)), new SituationalIntentionState(),
                InstalledRunFixtures.newState(), PROFESSION, GENETICS, RegistryAccess.EMPTY, this.random, GAME_TIME,
                at(TimeOfDay.AT_10_00), this.wallClockNanos);

        // Assert
        assertNotEquals(this.currentGeneration(), otherPlanning.currentDayGeneration());
    }

    // ---- fixtures ----

    /**
     * Adopts today's heuristic day at 10:00, or, when tomorrow is staged, ticks on to just after the bedtime advance so
     * tomorrow's heuristic day is requested and staged.
     */
    private void adoptToday(boolean tomorrowIsStaged) {
        this.tick(at(TimeOfDay.AT_10_00));
        if (tomorrowIsStaged) {
            this.endTheDay(this.agenda);
            this.requestTomorrow(this.agenda);
        }
    }

    private long restDay() {
        return this.restDayNumber;
    }

    private void tick(long dayTime) {
        this.tick(this.agenda, dayTime);
    }

    private List<DuePlanRequest> tickAndReturnDueRequests(long dayTime) {
        return this.lifecycle.tick(VILLAGER_ID, this.planning, this.agenda, this.intentions, this.foreground, PROFESSION, GENETICS,
                RegistryAccess.EMPTY, this.random, this.gameTime, dayTime, this.wallClockNanos);
    }

    private void tick(AgendaExecutionState agendaToTick, long dayTime) {
        this.dueRequests.addAll(this.lifecycle.tick(VILLAGER_ID, this.planning, agendaToTick, this.intentions, this.foreground,
                PROFESSION, GENETICS, RegistryAccess.EMPTY, this.random, this.gameTime, dayTime, this.wallClockNanos));
    }

    private DailyPlanningLifecycle newLifecycle(boolean planCapabilityEnabled) {
        InferenceGate gate = mock(InferenceGate.class);
        when(gate.isEnabled(InferenceCapability.PLAN)).thenReturn(planCapabilityEnabled);
        FixedDurationBehaviorCatalog catalog = HeuristicPlannerFixtures.catalogOf(HeuristicPlannerFixtures.DESCRIPTORS);
        Set<IntentionSituationalRule> rules = catalog.getAllDescriptors().stream()
                .filter(descriptor -> descriptor.getPlanUses().contains(InvocationUse.SITUATIONAL))
                .map(descriptor -> new FakeIntentionSituationalRule(
                        descriptor.getKey(), SituationalTier.OPPORTUNISTIC, ClockTicks.ONE))
                .collect(Collectors.toSet());
        return new DailyPlanningLifecycle(this.weekCycle, catalog, new SituationalIntentionRules(rules, catalog),
                new AgendaConfig(10), mock(ForegroundActionExecutor.class), HeuristicPlannerFixtures.planner(this.weekCycle),
                mock(PlanRequestAssembler.class), mock(PlanRequestService.class), gate);
    }

    /**
     * Fails every due request into the planning mailbox, as a stream that ends without a response does.
     */
    private void flushQueuedRequests() {
        for (DuePlanRequest due : this.dueRequests) {
            this.planning.deliver(new PlanningArrival.Failed(due.generation(), due.calendarDay(), PlanAuthor.SIS));
        }
        this.dueRequests.clear();
    }

    private int queuedRequests() {
        return this.dueRequests.size();
    }

    private PlanningGeneration currentGeneration() {
        return this.planning.currentDayGeneration();
    }

    private void advanceAgenda(AgendaExecutionState agendaToAdvance, long dayTime) {
        agendaToAdvance.advanceBlocksAndPauses(GAME_TIME, dayTime, null, null, false);
    }

    /**
     * Advances the agenda to its bedtime as the arbiter does, then ticks the lifecycle on the following tick.
     */
    private void endTheDay(AgendaExecutionState agendaToAdvance) {
        long bedtime = this.planning.getAdoptedBundle().datedBedtime().dayTime();
        this.advanceAgenda(agendaToAdvance, bedtime);
    }

    /**
     * Ticks the lifecycle after the day is over, so tomorrow is requested, and returns that request's generation.
     */
    private PlanningGeneration requestTomorrow(AgendaExecutionState agendaToTick) {
        long afterBedtime = this.planning.getAdoptedBundle().datedBedtime().dayTime() + 1;
        this.tick(agendaToTick, afterBedtime);
        assertTrue(this.planning.hasNextDayRequest(NEXT_DAY));
        // Tomorrow's request is the generation issued after the current day's
        return new PlanningGeneration(this.currentGeneration().sequence() + 1);
    }

    private PlanningArrival deliveredCommittingNextWake(PlanningGeneration generation,
                                                        PlanAuthor author,
                                                        long day,
                                                        TimeOfDay nominalNextWake) {
        return new PlanningArrival.Delivered(this.bundle(generation, author, day,
                this.planning.currentDayNominalWake(), nominalNextWake));
    }

    private PlanningArrival deliveredWithBlocks(PlanningGeneration generation,
                                                PlanAuthor author,
                                                long day,
                                                TimeOfDay nominalWake,
                                                AgendaBlock... blocks) {
        return new PlanningArrival.Delivered(this.bundle(generation, author, day, nominalWake, TimeOfDay.AT_07_00, blocks));
    }

    private PlanningBundle bundle(PlanningGeneration generation,
                                  PlanAuthor author,
                                  long day,
                                  TimeOfDay nominalWake,
                                  TimeOfDay nominalNextWake,
                                  AgendaBlock... blocks) {
        return PlanningBundle.builder()
                .generation(generation)
                .author(author)
                .calendarDay(day)
                .sleepSchedule(DaySleepSchedule.builder()
                        .nominalWake(nominalWake)
                        .nominalBedtime(TimeOfDay.AT_21_00)
                        .nominalNextWake(nominalNextWake)
                        .wakeSleepOffset(GameTicks.of(0))
                        .build())
                .agenda(List.of(blocks))
                .situationalIntentions(List.of())
                .build();
    }

    /**
     * Returns a schedule waking at 02:30, a wake no profile uses by default, with no personal offset.
     */
    private DaySleepSchedule savedSchedule(TimeOfDay nominalBedtime, TimeOfDay nominalNextWake) {
        return DaySleepSchedule.builder()
                .nominalWake(TimeOfDay.AT_02_30)
                .nominalBedtime(nominalBedtime)
                .nominalNextWake(nominalNextWake)
                .wakeSleepOffset(GameTicks.of(0))
                .build();
    }

    private static long midnightOf(long calendarDay) {
        return WorldCalendar.absoluteTickForCivil(calendarDay, 0);
    }

}
