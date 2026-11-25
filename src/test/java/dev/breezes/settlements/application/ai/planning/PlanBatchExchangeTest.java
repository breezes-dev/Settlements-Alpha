package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.inference.plan.PlanningRequestCapture;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningArrival;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

class PlanBatchExchangeTest {

    private static final long DAY = 5L;
    private static final UUID REQUEST_ID = new UUID(1L, 0L);
    private static final UUID FIRST_ID = new UUID(0L, 1L);
    private static final UUID SECOND_ID = new UUID(0L, 2L);
    private static final PlanningGeneration FIRST_GENERATION = new PlanningGeneration(11);
    private static final PlanningGeneration SECOND_GENERATION = new PlanningGeneration(12);
    // Bounds every wait on another thread, so a broken exchange fails the test instead of hanging the suite
    private static final Duration JOIN_LIMIT = Duration.ofSeconds(5);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(10);

    private final DailyPlanningState firstPlanning = new DailyPlanningState();
    private final DailyPlanningState secondPlanning = new DailyPlanningState();
    private final PlanBatchExchange exchange = new PlanBatchExchange(REQUEST_ID,
            Map.of(FIRST_ID, capture(FIRST_GENERATION), SECOND_ID, capture(SECOND_GENERATION)),
            Map.of(FIRST_ID, this.firstPlanning, SECOND_ID, this.secondPlanning));

    // ---- lines ----

    @Test
    void onLine_withAnAcceptedPlan_deliversTheBundleOfTheCapturedRequest() {
        // Act
        this.exchange.onLine(emptyPlanLine(FIRST_ID));

        // Assert
        PlanningArrival.Delivered delivered = assertInstanceOf(PlanningArrival.Delivered.class, this.firstPlanning.pollArrival());
        assertEquals(FIRST_GENERATION, delivered.generation());
        assertEquals(DAY, delivered.calendarDay());
        assertEquals(PlanAuthor.SIS, delivered.author());
        assertNull(this.secondPlanning.pollArrival());
    }

    @Test
    void onLine_withAFailureLine_deliversAFailedArrivalForTheCapturedRequest() {
        // Act
        this.exchange.onLine(failureLine(SECOND_ID));

        // Assert
        assertEquals(new PlanningArrival.Failed(SECOND_GENERATION, DAY, PlanAuthor.SIS), this.secondPlanning.pollArrival());
        assertNull(this.firstPlanning.pollArrival());
    }

    @Test
    void onLine_withARejectedPlan_deliversAFailedArrivalForTheCapturedRequest() {
        // Arrange
        String planWithoutItsMembers = "{\"villagerId\":\"" + FIRST_ID + "\",\"plan\":{}}";

        // Act
        this.exchange.onLine(planWithoutItsMembers);

        // Assert
        assertEquals(new PlanningArrival.Failed(FIRST_GENERATION, DAY, PlanAuthor.SIS), this.firstPlanning.pollArrival());
    }

    @Test
    void onLine_withAnIgnoredLine_deliversNothingAndKeepsEveryCapture() {
        // Arrange
        this.exchange.onLine("not a json object");
        this.exchange.onLine(failureLine(new UUID(0L, 99L)));

        // Act
        this.exchange.onComplete();

        // Assert
        assertEquals(new PlanningArrival.Failed(FIRST_GENERATION, DAY, PlanAuthor.SIS), this.firstPlanning.pollArrival());
        assertEquals(new PlanningArrival.Failed(SECOND_GENERATION, DAY, PlanAuthor.SIS), this.secondPlanning.pollArrival());
    }

    @Test
    void onLine_withARepeatedLine_deliversOnlyTheFirst() {
        // Arrange
        this.exchange.onLine(emptyPlanLine(FIRST_ID));

        // Act
        this.exchange.onLine(emptyPlanLine(FIRST_ID));
        this.exchange.onLine(failureLine(FIRST_ID));

        // Assert
        assertInstanceOf(PlanningArrival.Delivered.class, this.firstPlanning.pollArrival());
        assertNull(this.firstPlanning.pollArrival());
    }

    // ---- the end of the stream ----

    @Test
    void onComplete_failsEveryVillagerStillHeld_andNoOneAlreadyAnswered() {
        // Arrange
        this.exchange.onLine(emptyPlanLine(FIRST_ID));

        // Act
        this.exchange.onComplete();

        // Assert
        assertInstanceOf(PlanningArrival.Delivered.class, this.firstPlanning.pollArrival());
        assertNull(this.firstPlanning.pollArrival());
        assertEquals(new PlanningArrival.Failed(SECOND_GENERATION, DAY, PlanAuthor.SIS), this.secondPlanning.pollArrival());
    }

    @Test
    void onComplete_calledTwice_failsEachVillagerOnce() {
        // Arrange
        this.exchange.onComplete();

        // Act
        this.exchange.onComplete();

        // Assert
        assertInstanceOf(PlanningArrival.Failed.class, this.firstPlanning.pollArrival());
        assertNull(this.firstPlanning.pollArrival());
    }

    // ---- cancellation ----

    @Test
    void cancel_stopsLaterLinesAndCompletionFromDeliveringAnything() {
        // Arrange
        this.exchange.cancel();

        // Act
        this.exchange.onLine(emptyPlanLine(FIRST_ID));
        this.exchange.onComplete();

        // Assert
        assertNull(this.firstPlanning.pollArrival());
        assertNull(this.secondPlanning.pollArrival());
    }

    @Test
    void cancel_returnsOnlyOnceTheArrivalOfALineAnsweringOnAnotherThreadIsDelivered() throws InterruptedException {
        // Arrange: a line has released its villager's capture and is delivering the arrival when the exchange is canceled
        DailyPlanningState planning = spy(new DailyPlanningState());
        CountDownLatch deliveryHeld = new CountDownLatch(1);
        CountDownLatch deliveryReleased = new CountDownLatch(1);
        doAnswer(invocation -> {
            deliveryHeld.countDown();
            assertTrue(deliveryReleased.await(JOIN_LIMIT.toMillis(), TimeUnit.MILLISECONDS), "the delivery should be released");
            return invocation.callRealMethod();
        }).when(planning).deliver(any());
        PlanBatchExchange heldExchange = new PlanBatchExchange(REQUEST_ID, Map.of(FIRST_ID, capture(FIRST_GENERATION)),
                Map.of(FIRST_ID, planning));
        Thread lineThread = Thread.ofPlatform().start(() -> heldExchange.onLine(emptyPlanLine(FIRST_ID)));
        assertTrue(deliveryHeld.await(JOIN_LIMIT.toMillis(), TimeUnit.MILLISECONDS), "the line should reach its delivery");
        AtomicReference<PlanningArrival> arrivalWhenCancelReturned = new AtomicReference<>();

        // Act
        Thread cancelThread = Thread.ofPlatform().start(() -> {
            heldExchange.cancel();
            arrivalWhenCancelReturned.set(planning.pollArrival());
        });
        awaitBlockedOrTerminated(cancelThread);
        deliveryReleased.countDown();
        assertTrue(lineThread.join(JOIN_LIMIT), "the line should finish");
        assertTrue(cancelThread.join(JOIN_LIMIT), "the cancellation should finish");

        // Assert: the line's arrival is delivered before cancel returns
        assertInstanceOf(PlanningArrival.Delivered.class, arrivalWhenCancelReturned.get());
    }

    // ---- isolation ----

    @Test
    void twoExchangesHoldingTheSameVillager_answerEachCaptureOnlyFromItsOwnStream() {
        // Arrange
        DailyPlanningState planning = new DailyPlanningState();
        PlanningGeneration laterGeneration = new PlanningGeneration(40);
        PlanBatchExchange earlier = new PlanBatchExchange(REQUEST_ID, Map.of(FIRST_ID, capture(FIRST_GENERATION)), Map.of(FIRST_ID, planning));
        PlanBatchExchange later = new PlanBatchExchange(REQUEST_ID, Map.of(FIRST_ID, capture(laterGeneration)), Map.of(FIRST_ID, planning));

        // Act
        later.onLine(emptyPlanLine(FIRST_ID));
        earlier.onComplete();

        // Assert
        assertEquals(laterGeneration, planning.pollArrival().generation());
        assertEquals(new PlanningArrival.Failed(FIRST_GENERATION, DAY, PlanAuthor.SIS), planning.pollArrival());
        assertNull(planning.pollArrival());
    }

    // ---- construction ----

    @Test
    void construction_withAVillagerThatHasNoPlanningState_isRejected() {
        // Act + Assert
        assertThrows(IllegalArgumentException.class,
                () -> new PlanBatchExchange(REQUEST_ID, Map.of(FIRST_ID, capture(FIRST_GENERATION)), Map.of()));
    }

    // ---- fixtures ----

    private static PlanningRequestCapture capture(PlanningGeneration generation) {
        return PlanningRequestCapture.builder()
                .generation(generation)
                .calendarDay(DAY)
                .nominalWake(TimeOfDay.AT_07_00)
                .wakeSleepOffset(GameTicks.of(0))
                .menu(Map.of())
                .build();
    }

    /**
     * Waits until the thread blocks or finishes, by which point a call that overlaps a held line has either waited
     * for the line or run to its end.
     */
    private static void awaitBlockedOrTerminated(Thread thread) throws InterruptedException {
        // A bounded count of short joins stands in for a deadline, since no latch can signal a thread blocking on a monitor
        long attemptsWithinJoinLimit = JOIN_LIMIT.dividedBy(POLL_INTERVAL);
        for (long attempt = 0; attempt < attemptsWithinJoinLimit && !isBlockedOrTerminated(thread); attempt++) {
            thread.join(POLL_INTERVAL);
        }
        assertTrue(isBlockedOrTerminated(thread), "the overlapping call should block or finish");
    }

    private static boolean isBlockedOrTerminated(Thread thread) {
        Thread.State state = thread.getState();
        return state == Thread.State.BLOCKED || state == Thread.State.TERMINATED;
    }

    private static String emptyPlanLine(UUID villagerId) {
        return "{\"villagerId\":\"" + villagerId + "\",\"plan\":{"
                + "\"sleep\":{\"bedtime\":\"21:00\",\"wakeTomorrow\":\"07:00\"},\"agenda\":[],\"situational\":[]}}";
    }

    private static String failureLine(UUID villagerId) {
        return "{\"villagerId\":\"" + villagerId + "\",\"failure\":{\"reasonCode\":\"DEADLINE_EXCEEDED\"}}";
    }

}
