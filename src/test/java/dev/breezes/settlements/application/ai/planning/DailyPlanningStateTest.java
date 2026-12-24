package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.planning.DailyPlanningState.ArrivalDecision;
import dev.breezes.settlements.application.ai.planning.DailyPlanningState.PromotionOutcome;
import dev.breezes.settlements.domain.ai.planning.DatedSleepSchedule;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningArrival;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DailyPlanningStateTest {

    private static final long DAY = 5;
    private static final long NEXT_DAY = DAY + 1;
    private static final TimeOfDay WAKE = TimeOfDay.AT_07_00;
    private static final TimeOfDay OTHER_WAKE = TimeOfDay.AT_08_00;
    private static final PlanningGeneration FIRST = new PlanningGeneration(1);
    private static final PlanningGeneration SECOND = new PlanningGeneration(2);
    private static final PlanningGeneration THIRD = new PlanningGeneration(3);
    // The level reports a negative rate for vanilla's one-to-one day time
    private static final float VANILLA_RATE = -1F;
    private static final long CLOCK_TIME = 100_000L;
    private static final long REQUEST_TIME = 1_000L;
    private static final long RETRY_WAIT = 600L;
    private static final long SETTLE_NANOS = DailyPlanningState.SIS_REQUEST_SETTLE_DELAY.toNanos();

    private final DailyPlanningState state = new DailyPlanningState();

    @Test
    void accept_adoptsTheSisResult_whenItArrivesBeforeTheHeuristicOfTheSameGeneration() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningBundle sisResult = bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE);
        PlanningBundle heuristic = bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);

        // Act
        ArrivalDecision sisDecision = state.accept(delivered(sisResult), DAY);
        ArrivalDecision heuristicDecision = state.accept(delivered(heuristic), DAY);

        // Assert
        assertEquals(ArrivalDecision.ADOPTED, sisDecision);
        assertEquals(ArrivalDecision.IGNORED_OUTRANKED, heuristicDecision);
        assertSame(sisResult, state.getAdoptedBundle());
    }

    @Test
    void accept_replacesTheHeuristicResultWithTheSisResult_whenTheSisArrivesSecond() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningBundle heuristic = bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);
        PlanningBundle sisResult = bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE);
        state.accept(delivered(heuristic), DAY);

        // Act
        ArrivalDecision decision = state.accept(delivered(sisResult), DAY);

        // Assert
        assertEquals(ArrivalDecision.ADOPTED, decision);
        assertSame(sisResult, state.getAdoptedBundle());
    }

    @Test
    void accept_ignoresADuplicateDeliveryAfterAdoption() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningArrival arrival = delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE));
        state.accept(arrival, DAY);

        // Act
        ArrivalDecision decision = state.accept(arrival, DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_OUTRANKED, decision);
    }

    @Test
    void accept_ignoresAnOlderGenerationsResult_whenItArrivesAfterTheNewerWasRequested() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestCurrentDay(DAY, SECOND, WAKE);
        PlanningBundle older = bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE);

        // Act
        ArrivalDecision decision = state.accept(delivered(older), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
        assertNull(state.getAdoptedBundle());
    }

    @Test
    void accept_keepsTheNewerGenerationsResult_whenTheOlderGenerationsResultArrivesAfterIt() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestCurrentDay(DAY, SECOND, WAKE);
        PlanningBundle newer = bundle(SECOND, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);
        PlanningBundle older = bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE);
        state.accept(delivered(newer), DAY);

        // Act
        ArrivalDecision decision = state.accept(delivered(older), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
        assertSame(newer, state.getAdoptedBundle());
    }

    @Test
    void accept_ignoresAGenerationNeverRequestedForTheDay() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        ArrivalDecision decision = state.accept(delivered(bundle(THIRD, PlanAuthor.SIS, DAY, WAKE, WAKE)), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
    }

    @Test
    void accept_ignoresAResultForADayBeforeTheClocksDay_evenWhenItsGenerationIsStillRequested() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningArrival arrival = delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE));

        // Act
        ArrivalDecision decision = state.accept(arrival, DAY + 1);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
        assertNull(state.getAdoptedBundle());
    }

    @Test
    void accept_ignoresAResultForADayWithNoRequest() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        ArrivalDecision decision = state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY + 2, WAKE, WAKE)), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
    }

    @Test
    void accept_keepsTheAdoptedBundle_untilAResultOfTheNewGenerationIsAccepted() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningBundle first = bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);
        state.accept(delivered(first), DAY);

        // Act
        state.requestCurrentDay(DAY, SECOND, WAKE);
        PlanningBundle adoptedBeforeResult = state.getAdoptedBundle();
        PlanningBundle second = bundle(SECOND, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);
        ArrivalDecision decision = state.accept(delivered(second), DAY);

        // Assert
        assertSame(first, adoptedBeforeResult);
        assertEquals(ArrivalDecision.ADOPTED, decision);
        assertSame(second, state.getAdoptedBundle());
    }

    @Test
    void accept_stagesANextDayResult_withoutAdoptingIt() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningBundle current = bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);
        state.accept(delivered(current), DAY);

        // Act
        ArrivalDecision decision = state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);

        // Assert
        assertEquals(ArrivalDecision.STAGED, decision);
        assertSame(current, state.getAdoptedBundle());
    }

    @Test
    void accept_letsAStagedSisResultReplaceTheStagedHeuristic() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningBundle sisResult = bundle(SECOND, PlanAuthor.SIS, NEXT_DAY, WAKE, WAKE);
        state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);

        // Act
        ArrivalDecision decision = state.accept(delivered(sisResult), DAY);
        PromotionOutcome promotion = state.promoteNextDay(NEXT_DAY);

        // Assert
        assertEquals(ArrivalDecision.STAGED, decision);
        assertEquals(PromotionOutcome.PROMOTED_WITH_STAGED_RESULT, promotion);
        assertSame(sisResult, state.getAdoptedBundle());
    }

    @Test
    void accept_doesNotLetAStagedHeuristicReplaceTheStagedSis() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningBundle sisResult = bundle(SECOND, PlanAuthor.SIS, NEXT_DAY, WAKE, WAKE);
        state.accept(delivered(sisResult), DAY);

        // Act
        ArrivalDecision decision = state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);
        state.promoteNextDay(NEXT_DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_OUTRANKED, decision);
        assertSame(sisResult, state.getAdoptedBundle());
    }

    @Test
    void accept_adoptsAnSisResultAfterPromotion_whenOnlyTheHeuristicWasStaged() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);
        state.promoteNextDay(NEXT_DAY);
        PlanningBundle sisResult = bundle(SECOND, PlanAuthor.SIS, NEXT_DAY, WAKE, WAKE);

        // Act
        ArrivalDecision decision = state.accept(delivered(sisResult), NEXT_DAY);

        // Assert
        assertEquals(ArrivalDecision.ADOPTED, decision);
        assertSame(sisResult, state.getAdoptedBundle());
    }

    @Test
    void promoteNextDay_promotesTheRequestAwaitingAResult_whenNothingWasStaged() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningBundle current = bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);
        state.accept(delivered(current), DAY);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);

        // Act
        PromotionOutcome outcome = state.promoteNextDay(NEXT_DAY);
        ArrivalDecision decision = state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), NEXT_DAY);

        // Assert
        assertEquals(PromotionOutcome.PROMOTED_AWAITING_RESULT, outcome);
        assertEquals(SECOND, state.currentDayGeneration());
        assertEquals(ArrivalDecision.ADOPTED, decision);
        assertFalse(state.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void promoteNextDay_changesNothing_beforeTheNextDay() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningBundle staged = bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE);
        state.accept(delivered(staged), DAY);

        // Act
        PromotionOutcome outcome = state.promoteNextDay(DAY);

        // Assert
        assertEquals(PromotionOutcome.NO_CHANGE, outcome);
        assertNull(state.getAdoptedBundle());
        assertEquals(FIRST, state.currentDayGeneration());
        assertTrue(state.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void promoteNextDay_expiresTheRequest_whenItsDayHasPassed() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);

        // Act
        PromotionOutcome outcome = state.promoteNextDay(NEXT_DAY + 1);

        // Assert
        assertEquals(PromotionOutcome.EXPIRED, outcome);
        assertFalse(state.hasNextDayRequest(NEXT_DAY));
        assertEquals(FIRST, state.currentDayGeneration());
    }

    @Test
    void promoteNextDay_changesNothing_withoutANextDayRequest() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        PromotionOutcome outcome = state.promoteNextDay(NEXT_DAY);

        // Assert
        assertEquals(PromotionOutcome.NO_CHANGE, outcome);
    }

    @Test
    void stagedNextDayBundle_isNull_withoutANextDayRequest() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        PlanningBundle staged = state.stagedNextDayBundle();

        // Assert
        assertNull(staged);
    }

    @Test
    void stagedNextDayBundle_isNull_whileTheNextDayRequestAwaitsItsResult() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);

        // Act
        PlanningBundle staged = state.stagedNextDayBundle();

        // Assert
        assertNull(staged);
    }

    @Test
    void stagedNextDayBundle_isTheAcceptedNextDayResult_withoutBeingAdopted() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningBundle nextDayResult = bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE);

        // Act
        state.accept(delivered(nextDayResult), DAY);

        // Assert
        assertSame(nextDayResult, state.stagedNextDayBundle());
        assertNull(state.getAdoptedBundle());
    }

    @Test
    void stagedNextDayBundle_isTheOutrankingResult_whenASisResultReplacesTheStagedHeuristic() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningBundle sisResult = bundle(SECOND, PlanAuthor.SIS, NEXT_DAY, WAKE, WAKE);
        state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);

        // Act
        state.accept(delivered(sisResult), DAY);

        // Assert
        assertSame(sisResult, state.stagedNextDayBundle());
    }

    @Test
    void stagedNextDayBundle_isNullAndTheBundleIsAdopted_afterPromotion() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningBundle nextDayResult = bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE);
        state.accept(delivered(nextDayResult), DAY);

        // Act
        state.promoteNextDay(NEXT_DAY);

        // Assert
        assertNull(state.stagedNextDayBundle());
        assertSame(nextDayResult, state.getAdoptedBundle());
    }

    @Test
    void stagedNextDayBundle_isNull_whenACurrentDayRequestDiscardsTheNextDayRequest() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);

        // Act
        state.requestCurrentDay(NEXT_DAY, THIRD, WAKE);

        // Assert
        assertNull(state.stagedNextDayBundle());
    }

    @Test
    void stagedNextDayBundle_isNull_whenTheNextDayRequestExpired() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);

        // Act
        state.promoteNextDay(NEXT_DAY + 1);

        // Assert
        assertNull(state.stagedNextDayBundle());
    }

    @Test
    void stagedNextDayBundle_isNull_afterAReset() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);

        // Act
        state.reset(REQUEST_TIME);

        // Assert
        assertNull(state.stagedNextDayBundle());
    }

    @Test
    void requestCurrentDay_discardsANextDayRequestForThatDayOrEarlier() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);

        // Act
        state.requestCurrentDay(NEXT_DAY, THIRD, WAKE);

        // Assert
        assertFalse(state.hasNextDayRequest(NEXT_DAY));
        assertEquals(THIRD, state.currentDayGeneration());
    }

    @Test
    void requestCurrentDay_discardsANextDayRequestForALaterDayThanTheDayAfter() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);

        // Act
        state.requestCurrentDay(DAY - 4, THIRD, WAKE);

        // Assert
        assertFalse(state.hasNextDayRequest(NEXT_DAY));
        assertEquals(THIRD, state.currentDayGeneration());
    }

    @Test
    void requestCurrentDay_keepsANextDayRequestForTheDayAfter() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);

        // Act
        state.requestCurrentDay(DAY, THIRD, WAKE);

        // Assert
        assertTrue(state.hasNextDayRequest(NEXT_DAY));
    }

    // ---- SIS requests ----

    @Test
    void canRequestCurrentDayFromSis_withNoCurrentDay_isFalse() {
        // Act + Assert
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_withAHeuristicResultAdopted_isTrue() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);

        // Act + Assert
        assertTrue(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_whileTheRequestIsInFlight_isFalse() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        state.markSisRequestInFlight(DAY);

        // Assert
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_afterASisFailure_isTrue() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.markSisRequestInFlight(DAY);

        // Act
        ArrivalDecision decision = state.accept(new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.SIS), DAY);

        // Assert
        assertEquals(ArrivalDecision.FAILURE_ACCEPTED, decision);
        assertTrue(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_withNoHoldSetAndANegativeClock_isTrue() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act + Assert
        assertTrue(state.canRequestCurrentDayFromSis(-REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_afterAReset_waitsTheSettleDelay() {
        // Arrange
        long resetTime = Long.MAX_VALUE - SETTLE_NANOS / 2;
        state.reset(resetTime);
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act + Assert
        assertFalse(state.canRequestCurrentDayFromSis(resetTime));
        assertFalse(state.canRequestCurrentDayFromSis(resetTime + SETTLE_NANOS - 1));
        assertTrue(state.canRequestCurrentDayFromSis(resetTime + SETTLE_NANOS));
    }

    @Test
    void canRequestNextDayFromSis_afterAReset_waitsTheSettleDelayThenAllowsOneRequest() {
        // Arrange
        state.reset(REQUEST_TIME);
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);

        // Act
        boolean duringTheDelay = state.canRequestNextDayFromSis(NEXT_DAY, REQUEST_TIME + SETTLE_NANOS - 1);
        boolean afterTheDelay = state.canRequestNextDayFromSis(NEXT_DAY, REQUEST_TIME + SETTLE_NANOS);
        state.markSisRequestInFlight(NEXT_DAY);
        state.accept(new PlanningArrival.Failed(SECOND, NEXT_DAY, PlanAuthor.SIS), DAY);

        // Assert
        assertFalse(duringTheDelay);
        assertTrue(afterTheDelay);
        assertFalse(state.canRequestNextDayFromSis(NEXT_DAY, REQUEST_TIME + SETTLE_NANOS));
    }

    @Test
    void canRequestCurrentDayFromSis_afterSisDelivers_isFalseForGood() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.markSisRequestInFlight(DAY);

        // Act
        state.accept(delivered(bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE)), DAY);

        // Assert
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME));
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME + RETRY_WAIT));
    }

    @Test
    void canRequestCurrentDayFromSis_whenOnlyTheHeuristicAnsweredTheInFlightRequest_isStillFalse() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.markSisRequestInFlight(DAY);

        // Act
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);

        // Assert
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_whenAStaleFailureArrives_staysInFlight() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestCurrentDay(DAY, SECOND, WAKE);
        state.markSisRequestInFlight(DAY);

        // Act
        ArrivalDecision decision = state.accept(new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.SIS), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_whenAStaleResultArrives_staysInFlight() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestCurrentDay(DAY, SECOND, WAKE);
        state.markSisRequestInFlight(DAY);

        // Act
        ArrivalDecision decision = state.accept(delivered(bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE)), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_beforeTheRetryWaitEnds_isFalse() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        state.holdSisRequestsUntil(DAY, REQUEST_TIME + RETRY_WAIT);

        // Assert
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME + RETRY_WAIT - 1));
        assertTrue(state.canRequestCurrentDayFromSis(REQUEST_TIME + RETRY_WAIT));
    }

    @Test
    void canRequestCurrentDayFromSis_afterANewGenerationReplacesTheRequest_dropsInFlightAndWait() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.markSisRequestInFlight(DAY);
        state.holdSisRequestsUntil(DAY, REQUEST_TIME + RETRY_WAIT);

        // Act
        state.requestCurrentDay(DAY, SECOND, WAKE);

        // Assert
        assertTrue(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    @Test
    void canRequestCurrentDayFromSis_afterNextDayIsPromoted_keepsThatDaysRetryWait() {
        // Arrange — tomorrow's request failed before midnight
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.markSisRequestInFlight(NEXT_DAY);
        state.accept(new PlanningArrival.Failed(SECOND, NEXT_DAY, PlanAuthor.SIS), DAY);
        state.holdSisRequestsUntil(NEXT_DAY, REQUEST_TIME + RETRY_WAIT);

        // Act
        state.promoteNextDay(NEXT_DAY);

        // Assert
        assertFalse(state.canRequestCurrentDayFromSis(REQUEST_TIME + RETRY_WAIT - 1));
        assertTrue(state.canRequestCurrentDayFromSis(REQUEST_TIME + RETRY_WAIT));
    }

    @Test
    void markSisRequestInFlight_forADayWithNoRequest_throws() {
        // Act + Assert
        assertThrows(IllegalStateException.class, () -> state.markSisRequestInFlight(DAY));
    }

    @Test
    void holdSisRequestsUntil_forADayWithNoRequest_changesNothing() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        state.holdSisRequestsUntil(NEXT_DAY, REQUEST_TIME + RETRY_WAIT);

        // Assert
        assertTrue(state.canRequestCurrentDayFromSis(REQUEST_TIME));
    }

    // ---- clock observations ----

    @Test
    void recordClockAndDetectJump_treatsTheFirstObservationAsABaseline() {
        // Act
        boolean isJump = state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);

        // Assert
        assertFalse(isJump);
    }

    @Test
    void recordClockAndDetectJump_treatsTheFirstObservationAfterAResetAsABaseline() {
        // Arrange
        state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);
        state.reset(0L);

        // Act
        boolean isJump = state.recordClockAndDetectJump(CLOCK_TIME - 10_000, VANILLA_RATE);

        // Assert
        assertFalse(isJump);
    }

    @Test
    void recordClockAndDetectJump_acceptsAOneTickStep_inVanillaMode() {
        // Arrange
        state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);

        // Act
        boolean isJump = state.recordClockAndDetectJump(CLOCK_TIME + 1, VANILLA_RATE);

        // Assert
        assertFalse(isJump);
    }

    @Test
    void recordClockAndDetectJump_acceptsAStepAtTheRoundedUpRatePlusOne_butNotOneBeyond() {
        // Arrange
        float fractionalRate = 2.5F;
        long largestOrdinaryStep = (long) Math.ceil(fractionalRate) + 1;
        state.recordClockAndDetectJump(CLOCK_TIME, fractionalRate);

        // Act
        boolean atThreshold = state.recordClockAndDetectJump(CLOCK_TIME + largestOrdinaryStep, fractionalRate);
        boolean beyondThreshold = state.recordClockAndDetectJump(CLOCK_TIME + 2 * largestOrdinaryStep + 1, fractionalRate);

        // Assert
        assertFalse(atThreshold);
        assertTrue(beyondThreshold);
    }

    @ParameterizedTest
    @ValueSource(floats = {0F, Float.NaN})
    void recordClockAndDetectJump_treatsAZeroOrNanRateAsNoAdvance_soOneTickIsOrdinaryAndTwoIsAJump(float rate) {
        // Arrange
        state.recordClockAndDetectJump(CLOCK_TIME, rate);

        // Act
        boolean oneTick = state.recordClockAndDetectJump(CLOCK_TIME + 1, rate);
        boolean twoTicks = state.recordClockAndDetectJump(CLOCK_TIME + 3, rate);

        // Assert
        assertFalse(oneTick);
        assertTrue(twoTicks);
    }

    @Test
    void recordClockAndDetectJump_judgesAnAdvanceAgainstTheLargerOfThePreviousAndCurrentRates() {
        // Arrange
        float fastRate = 20F;
        long stepOnlyTheFastRateExplains = (long) Math.ceil(fastRate);
        state.recordClockAndDetectJump(CLOCK_TIME, fastRate);

        // Act
        boolean afterSlowdown = state.recordClockAndDetectJump(CLOCK_TIME + stepOnlyTheFastRateExplains, VANILLA_RATE);
        boolean afterSpeedup = state.recordClockAndDetectJump(CLOCK_TIME + 2 * stepOnlyTheFastRateExplains, fastRate);

        // Assert
        assertFalse(afterSlowdown);
        assertFalse(afterSpeedup);
    }

    @Test
    void recordClockAndDetectJump_acceptsNoChange_whenDaylightIsFrozen() {
        // Arrange
        state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);

        // Act
        boolean isJump = state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);

        // Assert
        assertFalse(isJump);
    }

    @Test
    void recordClockAndDetectJump_detectsAOneTickDecreaseAsABackwardJump() {
        // Arrange
        state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);

        // Act
        boolean isJump = state.recordClockAndDetectJump(CLOCK_TIME - 1, VANILLA_RATE);

        // Assert
        assertTrue(isJump);
    }

    @Test
    void recordClockAndDetectJump_detectsALargeAdvanceAsAForwardJump() {
        // Arrange
        state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);

        // Act
        boolean isJump = state.recordClockAndDetectJump(CLOCK_TIME + 6_000, VANILLA_RATE);

        // Assert
        assertTrue(isJump);
    }

    @Test
    void recordClockAndDetectJump_comparesAfterAJumpAgainstTheJumpsObservation() {
        // Arrange
        state.recordClockAndDetectJump(CLOCK_TIME, VANILLA_RATE);
        state.recordClockAndDetectJump(CLOCK_TIME + 6_000, VANILLA_RATE);

        // Act
        boolean nextStep = state.recordClockAndDetectJump(CLOCK_TIME + 6_001, VANILLA_RATE);
        boolean nextJump = state.recordClockAndDetectJump(CLOCK_TIME - 6_000, VANILLA_RATE);

        // Assert
        assertFalse(nextStep);
        assertTrue(nextJump);
    }

    @Test
    void requestNextDay_rejectsADayThatIsNotExactlyOneAfterTheCurrentDay() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> state.requestNextDay(DAY + 2, SECOND, WAKE));
        assertThrows(IllegalArgumentException.class, () -> state.requestNextDay(DAY, SECOND, WAKE));
    }

    @Test
    void requestNextDay_rejectsARequestWithoutACurrentDay() {
        // Act, Assert
        assertThrows(IllegalStateException.class, () -> state.requestNextDay(NEXT_DAY, SECOND, WAKE));
    }

    @Test
    void requestNextDay_replacesTheEarlierRequestAndItsStagedResult() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.accept(delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, WAKE, WAKE)), DAY);

        // Act
        state.requestNextDay(NEXT_DAY, THIRD, WAKE);
        PromotionOutcome outcome = state.promoteNextDay(NEXT_DAY);

        // Assert
        assertEquals(PromotionOutcome.PROMOTED_AWAITING_RESULT, outcome);
        assertEquals(THIRD, state.currentDayGeneration());
        assertNull(state.getAdoptedBundle());
    }

    @Test
    void accept_discardsTheNextDayRequest_whenAReplacementCommitsADifferentNextWake() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.requestCurrentDay(DAY, THIRD, WAKE);

        // Act
        state.accept(delivered(bundle(THIRD, PlanAuthor.SIS, DAY, WAKE, OTHER_WAKE)), DAY);

        // Assert
        assertFalse(state.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void accept_keepsTheNextDayRequest_whenAReplacementCommitsTheSameNextWake() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.requestCurrentDay(DAY, THIRD, WAKE);

        // Act
        state.accept(delivered(bundle(THIRD, PlanAuthor.SIS, DAY, WAKE, WAKE)), DAY);

        // Assert
        assertTrue(state.hasNextDayRequest(NEXT_DAY));
    }

    @Test
    void accept_rejectsADeliveredBundleWhoseNominalWakeDiffersFromTheRequestedWake() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningArrival mismatched = delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, OTHER_WAKE, OTHER_WAKE));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> state.accept(mismatched, DAY));
        assertNull(state.getAdoptedBundle());
    }

    @Test
    void accept_rejectsAStagedBundleWhoseNominalWakeDiffersFromTheRequestedWake() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        PlanningArrival mismatched = delivered(bundle(SECOND, PlanAuthor.HEURISTIC, NEXT_DAY, OTHER_WAKE, OTHER_WAKE));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> state.accept(mismatched, DAY));
    }

    @Test
    void accept_acceptsAFailureForTheWantedGeneration_withoutChangingState() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        ArrivalDecision decision = state.accept(new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.SIS), DAY);

        // Assert
        assertEquals(ArrivalDecision.FAILURE_ACCEPTED, decision);
        assertNull(state.getAdoptedBundle());
        assertEquals(FIRST, state.currentDayGeneration());
    }

    @Test
    void accept_ignoresAFailureForAGenerationThatIsNoLongerWanted() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestCurrentDay(DAY, SECOND, WAKE);

        // Act
        ArrivalDecision decision = state.accept(new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.SIS), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
    }

    @Test
    void accept_acceptsAnSisFailure_afterAHeuristicResultWasAccepted_andKeepsThatResultAdopted() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        PlanningBundle heuristic = bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);
        state.accept(delivered(heuristic), DAY);

        // Act
        ArrivalDecision decision = state.accept(new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.SIS), DAY);

        // Assert
        assertEquals(ArrivalDecision.FAILURE_ACCEPTED, decision);
        assertSame(heuristic, state.getAdoptedBundle());
    }

    @Test
    void accept_adoptsAHeuristicResult_afterAnSisFailureOfTheSameGeneration() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.accept(new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.SIS), DAY);
        PlanningBundle heuristic = bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE);

        // Act
        ArrivalDecision decision = state.accept(delivered(heuristic), DAY);

        // Assert
        assertEquals(ArrivalDecision.ADOPTED, decision);
        assertSame(heuristic, state.getAdoptedBundle());
    }

    @Test
    void accept_ignoresAHeuristicFailure_afterAHeuristicResultWasAccepted() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);

        // Act
        ArrivalDecision decision = state.accept(new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.HEURISTIC), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_OUTRANKED, decision);
    }

    @Test
    void committedNominalWakeFor_isPresentOnlyForTheDayAfterTheAdoptedBundlesDay() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, OTHER_WAKE)), DAY);

        // Act, Assert
        assertEquals(OTHER_WAKE, state.committedNominalWakeFor(DAY + 1).orElseThrow());
        assertTrue(state.committedNominalWakeFor(DAY).isEmpty());
        assertTrue(state.committedNominalWakeFor(DAY + 2).isEmpty());
    }

    @Test
    void committedNominalWakeFor_isEmpty_whenNothingIsAdopted() {
        // Act, Assert
        assertTrue(state.committedNominalWakeFor(DAY).isEmpty());
    }

    @Test
    void restoredSleepScheduleFor_isPresentOnlyForTheDayItPlans() {
        // Arrange
        DaySleepSchedule saved = sleepSchedule(WAKE, OTHER_WAKE);
        state.restoreSleepSchedule(new DatedSleepSchedule(DAY, saved));

        // Act, Assert
        assertEquals(saved, state.restoredSleepScheduleFor(DAY).orElseThrow());
        assertTrue(state.restoredSleepScheduleFor(DAY - 1).isEmpty());
        assertTrue(state.restoredSleepScheduleFor(DAY + 1).isEmpty());
    }

    @Test
    void committedNominalWakeFor_whenOnlyASleepScheduleIsRestored_isItsNextWakeForTheDayAfter() {
        // Arrange
        state.restoreSleepSchedule(new DatedSleepSchedule(DAY, sleepSchedule(WAKE, OTHER_WAKE)));

        // Act, Assert
        assertEquals(OTHER_WAKE, state.committedNominalWakeFor(DAY + 1).orElseThrow());
        assertTrue(state.committedNominalWakeFor(DAY).isEmpty());
        assertTrue(state.committedNominalWakeFor(DAY + 2).isEmpty());
    }

    @Test
    void accept_whenItAdoptsABundle_endsTheRestoredSleepSchedule() {
        // Arrange
        state.restoreSleepSchedule(new DatedSleepSchedule(DAY, sleepSchedule(WAKE, OTHER_WAKE)));
        state.requestCurrentDay(DAY, FIRST, WAKE);

        // Act
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);

        // Assert
        assertTrue(state.restoredSleepScheduleFor(DAY).isEmpty());
        assertEquals(WAKE, state.committedNominalWakeFor(DAY + 1).orElseThrow());
    }

    @Test
    void reset_discardsTheRestoredSleepSchedule() {
        // Arrange
        state.restoreSleepSchedule(new DatedSleepSchedule(DAY, sleepSchedule(WAKE, OTHER_WAKE)));

        // Act
        state.reset(0L);

        // Assert
        assertTrue(state.restoredSleepScheduleFor(DAY).isEmpty());
        assertTrue(state.committedNominalWakeFor(DAY + 1).isEmpty());
    }

    @Test
    void reset_forgetsBothDaysTheAdoptedBundleAndQueuedArrivals() {
        // Arrange
        state.requestCurrentDay(DAY, FIRST, WAKE);
        state.requestNextDay(NEXT_DAY, SECOND, WAKE);
        state.accept(delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE)), DAY);
        state.deliver(delivered(bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE)));

        // Act
        state.reset(0L);
        ArrivalDecision decision = state.accept(delivered(bundle(FIRST, PlanAuthor.SIS, DAY, WAKE, WAKE)), DAY);

        // Assert
        assertEquals(ArrivalDecision.IGNORED_STALE, decision);
        assertNull(state.getAdoptedBundle());
        assertNull(state.currentDayGeneration());
        assertFalse(state.hasNextDayRequest(NEXT_DAY));
        assertNull(state.pollArrival());
    }

    @Test
    void pollArrival_returnsQueuedArrivalsOldestFirst_thenNull() {
        // Arrange
        PlanningArrival first = delivered(bundle(FIRST, PlanAuthor.HEURISTIC, DAY, WAKE, WAKE));
        PlanningArrival second = new PlanningArrival.Failed(FIRST, DAY, PlanAuthor.SIS);
        state.deliver(first);
        state.deliver(second);

        // Act, Assert
        assertSame(first, state.pollArrival());
        assertSame(second, state.pollArrival());
        assertNull(state.pollArrival());
    }

    private static PlanningArrival delivered(PlanningBundle bundle) {
        return new PlanningArrival.Delivered(bundle);
    }

    private static PlanningBundle bundle(PlanningGeneration generation,
                                         PlanAuthor author,
                                         long calendarDay,
                                         TimeOfDay nominalWake,
                                         TimeOfDay nominalNextWake) {
        return PlanningBundle.builder()
                .generation(generation)
                .author(author)
                .calendarDay(calendarDay)
                .sleepSchedule(sleepSchedule(nominalWake, nominalNextWake))
                .agenda(List.of())
                .situationalIntentions(List.of())
                .build();
    }

    private static DaySleepSchedule sleepSchedule(TimeOfDay nominalWake, TimeOfDay nominalNextWake) {
        return DaySleepSchedule.builder()
                .nominalWake(nominalWake)
                .nominalBedtime(TimeOfDay.AT_21_00)
                .nominalNextWake(nominalNextWake)
                .wakeSleepOffset(GameTicks.of(0))
                .build();
    }

}
