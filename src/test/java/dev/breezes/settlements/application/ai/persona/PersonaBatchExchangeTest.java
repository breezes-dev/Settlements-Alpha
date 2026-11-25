package dev.breezes.settlements.application.ai.persona;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersonaBatchExchangeTest {

    private static final UUID FIRST_VILLAGER = new UUID(0L, 1L);
    private static final UUID SECOND_VILLAGER = new UUID(0L, 2L);
    private static final UUID REQUEST_ID = new UUID(0L, 99L);
    private static final UUID UNLISTED_VILLAGER = new UUID(0L, 3L);
    // Bounds every wait on another thread, so a broken exchange fails the test instead of hanging the suite
    private static final Duration JOIN_LIMIT = Duration.ofSeconds(5);

    private final List<PersonaArrival> arrivals = new ArrayList<>();
    private final PersonaBatchExchange exchange = new PersonaBatchExchange(REQUEST_ID,
            Set.of(FIRST_VILLAGER, SECOND_VILLAGER), this.arrivals::add);

    @Test
    void onLine_deliversTheAcceptedPersonaOfTheVillagerItNames() {
        // Arrange, Act
        this.exchange.onLine(personaLine(FIRST_VILLAGER, "They mend fences."));

        // Assert
        assertEquals(1, this.arrivals.size());
        PersonaArrival.Delivered delivered = assertInstanceOf(PersonaArrival.Delivered.class, this.arrivals.getFirst());
        assertEquals(FIRST_VILLAGER, delivered.villagerId());
        assertEquals("They mend fences.", delivered.personality().characterSketch());
    }

    @Test
    void onLine_theFirstLineForAVillagerWins() {
        // Arrange
        this.exchange.onLine(personaLine(FIRST_VILLAGER, "First."));

        // Act
        this.exchange.onLine(personaLine(FIRST_VILLAGER, "Second."));
        this.exchange.onLine(failureLine(FIRST_VILLAGER));
        this.exchange.onComplete();

        // Assert: one arrival for the first villager, then the second villager's failure and the batch end at completion
        assertEquals(3, this.arrivals.size());
        assertEquals("First.", assertInstanceOf(PersonaArrival.Delivered.class, this.arrivals.get(0)).personality().characterSketch());
        assertEquals(new PersonaArrival.Failed(SECOND_VILLAGER), this.arrivals.get(1));
        assertInstanceOf(PersonaArrival.BatchEnded.class, this.arrivals.get(2));
    }

    @Test
    void onLine_aFailureLineFailsOnlyItsVillager() {
        // Arrange, Act
        this.exchange.onLine(failureLine(FIRST_VILLAGER));

        // Assert
        assertEquals(List.of(new PersonaArrival.Failed(FIRST_VILLAGER)), this.arrivals);
    }

    @Test
    void onLine_aRejectedPersonaFailsItsVillager() {
        // Arrange: a persona with a text that is not normalized is rejected, never repaired
        String line = personaLine(FIRST_VILLAGER, " leading space");

        // Act
        this.exchange.onLine(line);

        // Assert
        assertEquals(List.of(new PersonaArrival.Failed(FIRST_VILLAGER)), this.arrivals);
    }

    @Test
    void onLine_aLineThatNamesNoWaitingVillagerAnswersNobody() {
        // Arrange, Act
        this.exchange.onLine(personaLine(UNLISTED_VILLAGER, "Not in the batch."));
        this.exchange.onLine("not json");

        // Assert
        assertTrue(this.arrivals.isEmpty());
    }

    @Test
    void onComplete_failsEveryVillagerLeftOnce() {
        // Arrange
        this.exchange.onLine(personaLine(FIRST_VILLAGER, "Answered."));
        this.arrivals.clear();

        // Act
        this.exchange.onComplete();
        this.exchange.onComplete();

        // Assert
        assertEquals(List.of(new PersonaArrival.Failed(SECOND_VILLAGER), new PersonaArrival.BatchEnded(REQUEST_ID, 1)),
                this.arrivals);
    }

    @Test
    void onComplete_endsTheBatchOnceAfterEveryVillagerArrival() {
        // Arrange
        this.exchange.onLine(personaLine(FIRST_VILLAGER, "Answered."));

        // Act
        this.exchange.onComplete();
        this.exchange.onComplete();

        // Assert: the unanswered villager's failure precedes the one batch end
        assertEquals(3, this.arrivals.size());
        assertInstanceOf(PersonaArrival.Delivered.class, this.arrivals.get(0));
        assertEquals(new PersonaArrival.Failed(SECOND_VILLAGER), this.arrivals.get(1));
        assertEquals(new PersonaArrival.BatchEnded(REQUEST_ID, 1), this.arrivals.get(2));
    }

    @Test
    void onComplete_countsOnlyDeliveredVillagers() {
        // Arrange
        this.exchange.onLine(failureLine(FIRST_VILLAGER));
        this.exchange.onLine(personaLine(SECOND_VILLAGER, " not normalized"));

        // Act
        this.exchange.onComplete();

        // Assert
        assertEquals(new PersonaArrival.BatchEnded(REQUEST_ID, 0), this.arrivals.getLast());
    }

    @Test
    void cancel_answersNobodyAfterwards() {
        // Arrange
        this.exchange.cancel();

        // Act
        this.exchange.onLine(personaLine(FIRST_VILLAGER, "Too late."));
        this.exchange.onComplete();

        // Assert
        assertTrue(this.arrivals.isEmpty());
    }

    @Test
    void onComplete_endsTheBatchAfterTheArrivalOfALineAnsweringOnAnotherThread() throws InterruptedException {
        // Arrange: a line has released its villager and is enqueueing the arrival when the stream ends
        DeliveryHoldingArrivals heldArrivals = new DeliveryHoldingArrivals();
        PersonaBatchExchange heldExchange = new PersonaBatchExchange(REQUEST_ID, Set.of(FIRST_VILLAGER, SECOND_VILLAGER),
                heldArrivals);
        Thread lineThread = startLineHeldMidAnswer(heldExchange, heldArrivals, FIRST_VILLAGER);

        // Act
        Thread completionThread = Thread.ofPlatform().start(heldExchange::onComplete);
        awaitBlockedOrTerminated(completionThread);
        heldArrivals.releaseDelivery();
        assertTrue(lineThread.join(JOIN_LIMIT), "the line should finish");
        assertTrue(completionThread.join(JOIN_LIMIT), "the end of the stream should finish");

        // Assert: the line's delivery precedes the batch end and is counted in it
        List<PersonaArrival> recorded = heldArrivals.recorded();
        assertEquals(3, recorded.size());
        assertInstanceOf(PersonaArrival.Delivered.class, recorded.get(0));
        assertEquals(new PersonaArrival.Failed(SECOND_VILLAGER), recorded.get(1));
        assertEquals(new PersonaArrival.BatchEnded(REQUEST_ID, 1), recorded.get(2));
    }

    @Test
    void cancel_returnsOnlyOnceTheArrivalOfALineAnsweringOnAnotherThreadIsEnqueued() throws InterruptedException {
        // Arrange: a line has released its villager and is enqueueing the arrival when the exchange is cancelled
        DeliveryHoldingArrivals heldArrivals = new DeliveryHoldingArrivals();
        PersonaBatchExchange heldExchange = new PersonaBatchExchange(REQUEST_ID, Set.of(FIRST_VILLAGER, SECOND_VILLAGER),
                heldArrivals);
        Thread lineThread = startLineHeldMidAnswer(heldExchange, heldArrivals, FIRST_VILLAGER);
        AtomicInteger arrivalCountWhenCancelReturned = new AtomicInteger(-1);

        // Act
        Thread cancelThread = Thread.ofPlatform().start(() -> {
            heldExchange.cancel();
            arrivalCountWhenCancelReturned.set(heldArrivals.recorded().size());
        });
        awaitBlockedOrTerminated(cancelThread);
        heldArrivals.releaseDelivery();
        assertTrue(lineThread.join(JOIN_LIMIT), "the line should finish");
        assertTrue(cancelThread.join(JOIN_LIMIT), "the cancellation should finish");

        // Assert: the line's arrival is enqueued before cancel returns, and nothing after
        assertEquals(1, heldArrivals.recorded().size());
        assertEquals(1, arrivalCountWhenCancelReturned.get());
    }

    private static Thread startLineHeldMidAnswer(PersonaBatchExchange exchange, DeliveryHoldingArrivals heldArrivals,
                                                 UUID villagerId) throws InterruptedException {
        Thread lineThread = Thread.ofPlatform().start(() -> exchange.onLine(personaLine(villagerId, "Answered.")));
        assertTrue(heldArrivals.awaitDeliveryHeld(), "the line should reach its villager's arrival");
        return lineThread;
    }

    /**
     * Waits until the thread blocks or finishes, by which point a call that overlaps a held line has either waited
     * for the line or run to its end.
     */
    private static void awaitBlockedOrTerminated(Thread thread) {
        long limitNanos = System.nanoTime() + JOIN_LIMIT.toNanos();
        Thread.State state = thread.getState();
        while (state != Thread.State.BLOCKED && state != Thread.State.TERMINATED) {
            assertTrue(System.nanoTime() < limitNanos, "the overlapping call should block or finish");
            Thread.onSpinWait();
            state = thread.getState();
        }
    }

    private static String personaLine(UUID villagerId, String characterSketch) {
        return "{\"villagerId\":\"" + villagerId + "\",\"persona\":{\"characterSketch\":\"" + characterSketch
                + "\",\"phrasing\":\"They say what they saw.\",\"delivery\":\"They speak slowly.\"}}";
    }

    private static String failureLine(UUID villagerId) {
        return "{\"villagerId\":\"" + villagerId + "\",\"failure\":{\"reasonCode\":\"OUTPUT_INVALID\"}}";
    }

    /**
     * Records arrivals, holding the first delivered persona inside the call until released, so another call can
     * overlap a line that is mid-answer.
     */
    private static final class DeliveryHoldingArrivals implements Consumer<PersonaArrival> {

        private final CountDownLatch deliveryHeld = new CountDownLatch(1);
        private final CountDownLatch deliveryReleased = new CountDownLatch(1);
        private final List<PersonaArrival> recorded = new CopyOnWriteArrayList<>();

        @Override
        public void accept(PersonaArrival arrival) {
            if (arrival instanceof PersonaArrival.Delivered) {
                this.deliveryHeld.countDown();
                try {
                    if (!this.deliveryReleased.await(JOIN_LIMIT.toMillis(), TimeUnit.MILLISECONDS)) {
                        throw new IllegalStateException("The held delivery was never released");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            }
            this.recorded.add(arrival);
        }

        boolean awaitDeliveryHeld() throws InterruptedException {
            return this.deliveryHeld.await(JOIN_LIMIT.toMillis(), TimeUnit.MILLISECONDS);
        }

        void releaseDelivery() {
            this.deliveryReleased.countDown();
        }

        List<PersonaArrival> recorded() {
            return this.recorded;
        }

    }

}
