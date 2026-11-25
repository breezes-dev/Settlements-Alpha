package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.agenda.AgendaConfig;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceStreamHandle;
import dev.breezes.settlements.application.ai.inference.InferenceTransport;
import dev.breezes.settlements.application.ai.inference.grounding.Anchors;
import dev.breezes.settlements.application.ai.inference.grounding.PersonaBundle;
import dev.breezes.settlements.application.ai.inference.grounding.Snapshot;
import dev.breezes.settlements.application.ai.inference.plan.PlanCapabilityConfig;
import dev.breezes.settlements.application.ai.inference.plan.PlanningBatchRequest;
import dev.breezes.settlements.application.ai.inference.plan.PlanningRequestCapture;
import dev.breezes.settlements.application.ai.inference.plan.PlanningVillagerRequest;
import dev.breezes.settlements.domain.ai.planning.PlanAuthor;
import dev.breezes.settlements.domain.ai.planning.PlanningArrival;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.schedule.PlanDayType;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class PlanRequestServiceTest {

    private static final int BATCH_SIZE = PlanRequestService.SUB_BATCH_SIZE;
    private static final long WINDOW_NANOS = TimeUnit.SECONDS.toNanos(PlanRequestService.SUB_BATCH_WINDOW_SECONDS);
    private static final long DAY = 5L;
    private static final int DEADLINE_SECONDS = 42;

    private final FakeInferenceTransport transport = new FakeInferenceTransport();
    private final PlanRequestService service = new PlanRequestService(() -> this.transport,
            new PlanCapabilityConfig(true, DEADLINE_SECONDS), new AgendaConfig(10));

    // ---- batching ----

    @Test
    void pump_withAFullBatch_postsOneRequestWithoutWaitingForTheWindow() {
        // Arrange
        this.enqueueDistinctVillagers(BATCH_SIZE);

        // Act
        this.pumpAll(0L);

        // Assert
        assertEquals(1, this.transport.posts.size());
        PostedRequest post = this.transport.posts.getFirst();
        assertEquals(InferenceCapability.PLAN, post.capability());
        assertEquals(Duration.ofSeconds(DEADLINE_SECONDS), post.deadline());
        assertEquals(villagerIds(0, BATCH_SIZE), post.villagerIds());
        assertEquals(0, this.service.queuedRequestCount());
    }

    @Test
    void pump_withAPartialBatch_holdsItUntilTheWindowHasElapsed() {
        // Arrange
        this.enqueueDistinctVillagers(BATCH_SIZE - 1);
        this.pumpAll(0L);

        // Act
        this.service.pump(WINDOW_NANOS - 1);
        int postsBeforeWindow = this.transport.posts.size();
        this.service.pump(WINDOW_NANOS);

        // Assert
        assertEquals(0, postsBeforeWindow);
        assertEquals(1, this.transport.posts.size());
        assertEquals(villagerIds(0, BATCH_SIZE - 1), this.transport.posts.getFirst().villagerIds());
    }

    @Test
    void pump_whenTwoFullBatchesBecomeReady_postsOnlyOneBatchPerPump() {
        // Arrange - the second request for each villager cannot fill the first batch
        for (int i = 0; i < BATCH_SIZE; i++) {
            DailyPlanningState planning = new DailyPlanningState();
            this.enqueuePending(startPendingRequest(i, planning, new PlanningGeneration(2L * i + 1), DAY));
            this.enqueuePending(startPendingRequest(i, planning, new PlanningGeneration(2L * i + 2), DAY + 1));
            if (i < BATCH_SIZE - 1) {
                this.pumpAll(0L);
            }
        }

        // Act
        this.service.pump(0L);
        int postsAfterFirstPump = this.transport.posts.size();
        int queuedAfterFirstPump = this.service.queuedRequestCount();
        this.service.pump(0L);

        // Assert
        int expectedPostsAfterFirstPump = Math.min(2, PlanRequestService.MAX_BATCHES_PER_PUMP);
        assertEquals(expectedPostsAfterFirstPump, postsAfterFirstPump);
        assertEquals((2 - expectedPostsAfterFirstPump) * BATCH_SIZE, queuedAfterFirstPump);
        assertEquals(0, this.service.queuedRequestCount());
        assertEquals(2, this.transport.posts.size());
        assertEquals(villagerIds(0, BATCH_SIZE), this.transport.posts.get(0).villagerIds());
        assertEquals(villagerIds(0, BATCH_SIZE), this.transport.posts.get(1).villagerIds());
        assertFalse(this.transport.posts.get(0).requestId().equals(this.transport.posts.get(1).requestId()));
    }

    @Test
    void pump_withASecondRequestForTheSameVillager_postsItInALaterBatch() {
        // Arrange — a full batch of distinct villagers is ready, and the first villager is queued again behind it
        DailyPlanningState[] states = this.enqueueDistinctVillagers(BATCH_SIZE);
        this.enqueuePending(startPendingRequest(0, states[0], new PlanningGeneration(100), DAY + 1));

        // Act
        this.pumpAll(0L);
        int postsAfterFirstPass = this.transport.posts.size();
        int queuedAfterFirstPass = this.service.queuedRequestCount();
        this.service.pump(WINDOW_NANOS);

        // Assert
        assertEquals(1, postsAfterFirstPass);
        assertEquals(1, queuedAfterFirstPass);
        assertEquals(2, this.transport.posts.size());
        assertEquals(List.of(villagerId(0)), this.transport.posts.get(1).villagerIds());
        assertEquals(0, this.service.queuedRequestCount());
    }

    @Test
    void pump_withNothingQueued_postsNothing() {
        // Act
        this.service.pump(10 * WINDOW_NANOS);

        // Assert
        assertEquals(0, this.transport.posts.size());
        assertEquals(0, this.service.queuedRequestCount());
    }

    // ---- the per-tick budget ----

    @Test
    void pump_withMoreAssembliesQueuedThanTheBudget_runsOnlyTheBudgetEachCall() {
        // Arrange
        int[] runs = {0};
        int queued = PlanRequestService.MAX_ASSEMBLIES_PER_PUMP + 2;
        for (int i = 0; i < queued; i++) {
            PendingPlanRequest request = startPendingRequest(i, new DailyPlanningState(), new PlanningGeneration(i + 1), DAY);
            this.service.enqueue(deferredAssembly(request, () -> OptionalLong.of(DAY), () -> {
                runs[0]++;
                return request;
            }));
        }

        // Act
        this.service.pump(0L);
        int runsAfterFirstCall = runs[0];
        this.service.pump(0L);

        // Assert
        assertEquals(PlanRequestService.MAX_ASSEMBLIES_PER_PUMP, runsAfterFirstCall);
        assertEquals(queued, runs[0]);
        assertEquals(0, this.service.dueAssemblyCount());
    }

    @Test
    void pump_withIneligibleAssemblies_countsThemAgainstTheAssemblyBudget() {
        // Arrange - a full budget of removed villagers sits ahead of one eligible request
        for (int i = 0; i < PlanRequestService.MAX_ASSEMBLIES_PER_PUMP; i++) {
            PendingPlanRequest request = startPendingRequest(i, new DailyPlanningState(), new PlanningGeneration(i + 1), DAY);
            this.service.enqueue(deferredAssembly(request, OptionalLong::empty, () -> fail("Removed villager was read")));
        }
        this.enqueuePending(startPendingRequest(100, new DailyPlanningState(), new PlanningGeneration(100), DAY));

        // Act
        this.service.pump(0L);
        int queuedAfterFirstCall = this.service.queuedRequestCount();
        this.service.pump(0L);

        // Assert
        assertEquals(0, queuedAfterFirstCall);
        assertEquals(1, this.service.queuedRequestCount());
    }

    @Test
    void pump_whenTheGenerationWasReplacedBeforeAssembly_skipsTheOldGeneration() {
        // Arrange
        DailyPlanningState planning = new DailyPlanningState();
        PendingPlanRequest oldRequest = startPendingRequest(0, planning, new PlanningGeneration(1), DAY);
        this.service.enqueue(deferredAssembly(oldRequest, () -> OptionalLong.of(DAY), () -> fail("Superseded generation was read")));
        this.enqueuePending(startPendingRequest(0, planning, new PlanningGeneration(2), DAY));

        // Act
        this.service.pump(0L);
        this.service.pump(WINDOW_NANOS);

        // Assert
        assertEquals(1, this.transport.posts.size());
        assertEquals(List.of(villagerId(0)), this.transport.posts.getFirst().villagerIds());
        assertNull(planning.pollArrival());
    }

    @Test
    void pump_whenTheBrainResetsDuringTheBatchWindow_dropsTheAssembledRequest() {
        // Arrange
        DailyPlanningState planning = new DailyPlanningState();
        this.enqueuePending(startPendingRequest(0, planning, new PlanningGeneration(1), DAY));
        this.service.pump(0L);
        planning.reset(0L);

        // Act
        this.service.pump(WINDOW_NANOS);

        // Assert
        assertTrue(this.transport.posts.isEmpty());
        assertEquals(0, this.service.queuedRequestCount());
        assertNull(planning.pollArrival());
    }

    @Test
    void pump_whenTheClockRewindsBeforeTheVillagerTicks_releasesTheDroppedGeneration() {
        // Arrange
        DailyPlanningState planning = new DailyPlanningState();
        PlanningGeneration generation = new PlanningGeneration(1);
        PendingPlanRequest request = startPendingRequest(0, planning, generation, DAY);
        this.service.enqueue(deferredAssembly(request, () -> OptionalLong.of(DAY - 1),
                () -> fail("Rewound current-day request was read")));

        // Act
        this.service.pump(0L);

        // Assert - if the clock returns before the next villager tick, the failure can still end the pending request
        PlanningArrival arrival = planning.pollArrival();
        assertEquals(new PlanningArrival.Failed(generation, DAY, PlanAuthor.SIS), arrival);
        assertEquals(DailyPlanningState.ArrivalDecision.FAILURE_ACCEPTED, planning.accept(arrival, DAY));
        assertTrue(planning.canRequestCurrentDayFromSis(0L));
    }

    @Test
    void pump_whenTomorrowBecomesToday_keepsTheGenerationBeforeAndAfterPromotion() {
        // Arrange
        DailyPlanningState planning = new DailyPlanningState();
        planning.requestCurrentDay(DAY, new PlanningGeneration(1), TimeOfDay.AT_07_00);
        PendingPlanRequest tomorrow = startPendingRequest(0, planning, new PlanningGeneration(2), DAY + 1);
        long liveDay = DAY + 1;
        this.service.enqueue(deferredAssembly(tomorrow, () -> OptionalLong.of(liveDay), () -> tomorrow));

        // Act - the clock advances before the villager ticks, then the villager promotes the request
        this.service.pump(0L);
        planning.promoteNextDay(liveDay);
        this.service.pump(WINDOW_NANOS);

        // Assert
        assertEquals(1, this.transport.posts.size());
        assertEquals(List.of(villagerId(0)), this.transport.posts.getFirst().villagerIds());
        assertNull(planning.pollArrival());
    }

    @Test
    void pump_whenAnAssemblyThrows_failsThatRequestAndContinuesAssembling() {
        // Arrange
        DailyPlanningState planning = new DailyPlanningState();
        PlanningGeneration generation = new PlanningGeneration(1);
        PendingPlanRequest brokenRequest = startPendingRequest(0, planning, generation, DAY);
        this.service.enqueue(deferredAssembly(brokenRequest, () -> OptionalLong.of(DAY), () -> {
            throw new IllegalStateException("Assembly failed");
        }));
        this.enqueuePending(startPendingRequest(1, new DailyPlanningState(), new PlanningGeneration(2), DAY));

        // Act
        this.service.pump(0L);
        this.service.pump(WINDOW_NANOS);

        // Assert
        assertEquals(new PlanningArrival.Failed(generation, DAY, PlanAuthor.SIS), planning.pollArrival());
        assertEquals(1, this.transport.posts.size());
        assertEquals(List.of(villagerId(1)), this.transport.posts.getFirst().villagerIds());
    }

    // ---- resolving the transport ----

    @Test
    void transport_isNotResolvedUntilABatchIsSent() {
        // Arrange
        int[] resolutions = {0};
        PlanRequestService lazyService = new PlanRequestService(() -> {
            resolutions[0]++;
            return this.transport;
        }, new PlanCapabilityConfig(true, DEADLINE_SECONDS), new AgendaConfig(10));
        lazyService.enqueue(deferredAssembly(startPendingRequest(0, new DailyPlanningState(), new PlanningGeneration(1), DAY)));

        // Act
        lazyService.pump(0L);
        lazyService.cancelAll();
        int resolutionsBeforeTheSend = resolutions[0];
        lazyService.enqueue(deferredAssembly(startPendingRequest(0, new DailyPlanningState(), new PlanningGeneration(2), DAY)));
        lazyService.pump(0L);
        lazyService.pump(WINDOW_NANOS);

        // Assert
        assertEquals(0, resolutionsBeforeTheSend);
        assertEquals(1, resolutions[0]);
    }

    // ---- responses ----

    @Test
    void responseLines_reachTheExchangeOfTheirBatchAndAnswerTheVillagersTheyName() {
        // Arrange
        DailyPlanningState[] states = this.enqueueDistinctVillagers(BATCH_SIZE);
        this.pumpAll(0L);
        PostedRequest post = this.transport.posts.getFirst();

        // Act
        post.onLine().accept(emptyPlanLine(villagerId(1)));
        post.onLine().accept(failureLine(villagerId(0)));

        // Assert
        assertInstanceOf(PlanningArrival.Delivered.class, states[1].pollArrival());
        assertEquals(new PlanningArrival.Failed(new PlanningGeneration(1), DAY, PlanAuthor.SIS), states[0].pollArrival());
        assertNull(states[2].pollArrival());
    }

    @Test
    void streamCompletion_failsEveryVillagerSisDidNotAnswer_andClosesTheBatch() {
        // Arrange
        DailyPlanningState[] states = this.enqueueDistinctVillagers(BATCH_SIZE);
        this.pumpAll(0L);
        PostedRequest post = this.transport.posts.getFirst();
        post.onLine().accept(emptyPlanLine(villagerId(0)));
        int openWhileStreaming = this.service.openBatchCount();

        // Act
        post.handle().complete();

        // Assert
        assertEquals(1, openWhileStreaming);
        assertEquals(0, this.service.openBatchCount());
        assertInstanceOf(PlanningArrival.Delivered.class, states[0].pollArrival());
        assertNull(states[0].pollArrival());
        for (int i = 1; i < BATCH_SIZE; i++) {
            assertEquals(new PlanningArrival.Failed(new PlanningGeneration(i + 1), DAY, PlanAuthor.SIS), states[i].pollArrival());
        }
    }

    @Test
    void pump_whenTheHandleIsAlreadyCompleteOnReturn_failsTheVillagersAndLeavesNothingOpen() {
        // Arrange — a missing endpoint returns an already-complete handle
        this.transport.completeBeforeReturning = true;
        DailyPlanningState[] states = this.enqueueDistinctVillagers(BATCH_SIZE);

        // Act
        this.pumpAll(0L);

        // Assert
        assertEquals(0, this.service.openBatchCount());
        for (DailyPlanningState state : states) {
            assertInstanceOf(PlanningArrival.Failed.class, state.pollArrival());
        }
    }

    // ---- shutdown ----

    @Test
    void cancelAll_dropsAssembledRequestsWithoutPostingOrAnsweringThem() {
        // Arrange
        DailyPlanningState[] states = this.enqueueDistinctVillagers(BATCH_SIZE - 1);
        this.pumpAll(0L);

        // Act
        this.service.cancelAll();
        this.pumpAll(0L);
        this.service.pump(10 * WINDOW_NANOS);

        // Assert
        assertEquals(0, this.service.queuedRequestCount());
        assertEquals(0, this.transport.posts.size());
        assertNull(states[0].pollArrival());
        assertNull(states[1].pollArrival());
    }

    @Test
    void cancelAll_dropsAssembliesThatHaveNotRun() {
        // Arrange
        DailyPlanningState planning = new DailyPlanningState();
        PendingPlanRequest request = startPendingRequest(0, planning, new PlanningGeneration(1), DAY);
        this.service.enqueue(deferredAssembly(request, () -> OptionalLong.of(DAY), () -> fail("Cancelled assembly was run")));

        // Act
        this.service.cancelAll();
        this.service.pump(0L);

        // Assert
        assertEquals(0, this.service.dueAssemblyCount());
        assertNull(planning.pollArrival());
    }

    @Test
    void cancelAll_cancelsOpenHandles_andLaterLinesAndCompletionAnswerNobody() {
        // Arrange
        DailyPlanningState[] states = this.enqueueDistinctVillagers(BATCH_SIZE);
        this.pumpAll(0L);
        PostedRequest post = this.transport.posts.getFirst();

        // Act
        this.service.cancelAll();
        post.onLine().accept(emptyPlanLine(villagerId(0)));
        post.handle().complete();

        // Assert
        assertTrue(post.handle().cancelled);
        assertEquals(0, this.service.openBatchCount());
        for (DailyPlanningState state : states) {
            assertNull(state.pollArrival());
        }
    }

    @Test
    void cancelAll_restartsTheWindowForRequestsQueuedAfterwards() {
        // Arrange — a window opened before the cancel must not carry over
        this.enqueueDistinctVillagers(1);
        this.pumpAll(0L);
        this.service.cancelAll();
        this.enqueuePending(startPendingRequest(50, new DailyPlanningState(), new PlanningGeneration(1), DAY));

        // Act
        this.service.pump(WINDOW_NANOS);

        // Assert
        assertEquals(0, this.transport.posts.size());
    }

    // ---- the flush boundary ----

    @Test
    void shouldFlush_batchAtSizeRegardlessOfWindow_isDue() {
        assertTrue(PlanRequestService.shouldFlush(BATCH_SIZE, BATCH_SIZE, 0L, 0L, WINDOW_NANOS));
    }

    @Test
    void shouldFlush_partialBatchBeforeTheWindow_isNotDue() {
        assertFalse(PlanRequestService.shouldFlush(BATCH_SIZE - 1, BATCH_SIZE, WINDOW_NANOS - 1, 0L, WINDOW_NANOS));
    }

    @Test
    void shouldFlush_partialBatchAtTheWindowBoundary_isDue() {
        assertTrue(PlanRequestService.shouldFlush(1, BATCH_SIZE, WINDOW_NANOS, 0L, WINDOW_NANOS));
    }

    @Test
    void shouldFlush_emptyBatchPastTheWindow_isNeverDue() {
        assertFalse(PlanRequestService.shouldFlush(0, BATCH_SIZE, 10 * WINDOW_NANOS, 0L, WINDOW_NANOS));
    }

    // ---- fixtures ----

    /**
     * Queues one request per villager, villager i answering generation i + 1 for the test day.
     */
    private DailyPlanningState[] enqueueDistinctVillagers(int count) {
        DailyPlanningState[] states = new DailyPlanningState[count];
        for (int i = 0; i < count; i++) {
            states[i] = new DailyPlanningState();
            this.enqueuePending(startPendingRequest(i, states[i], new PlanningGeneration(i + 1), DAY));
        }
        return states;
    }

    private void enqueuePending(PendingPlanRequest request) {
        this.service.enqueue(deferredAssembly(request));
    }

    private static PlanRequestAssembly deferredAssembly(PendingPlanRequest request) {
        return deferredAssembly(request, () -> OptionalLong.of(DAY), () -> request);
    }

    private static PlanRequestAssembly deferredAssembly(PendingPlanRequest request,
                                                        Supplier<OptionalLong> liveCalendarDay,
                                                        Supplier<PendingPlanRequest> assembleRequest) {
        PlanningRequestCapture capture = request.capture();
        return PlanRequestAssembly.builder()
                .planning(request.planning())
                .due(new DuePlanRequest(capture.calendarDay(), capture.generation(), capture.nominalWake()))
                .liveCalendarDay(liveCalendarDay)
                .assembleRequest(assembleRequest)
                .build();
    }

    /**
     * Pumps at the given time until every queued assembly has run.
     */
    private void pumpAll(long nowNanos) {
        do {
            this.service.pump(nowNanos);
        } while (this.service.dueAssemblyCount() > 0);
    }

    private static PendingPlanRequest startPendingRequest(int villagerIndex,
                                                          DailyPlanningState planning,
                                                          PlanningGeneration generation,
                                                          long calendarDay) {
        TimeOfDay nominalWake = TimeOfDay.AT_07_00;
        if (calendarDay == DAY) {
            planning.requestCurrentDay(calendarDay, generation, nominalWake);
        } else {
            planning.requestNextDay(calendarDay, generation, nominalWake);
        }
        planning.markSisRequestInFlight(calendarDay);

        PlanningRequestCapture capture = PlanningRequestCapture.builder()
                .generation(generation)
                .calendarDay(calendarDay)
                .nominalWake(nominalWake)
                .wakeSleepOffset(GameTicks.of(0))
                .menu(Map.of())
                .build();
        PlanningVillagerRequest request = PlanningVillagerRequest.fromDomain()
                .villagerId(villagerId(villagerIndex))
                .capture(capture)
                .menuMetadata(Map.of())
                .persona(PersonaBundle.builder()
                        .name("Fixture Villager")
                        .profession("farmer")
                        .anchors(Anchors.builder().body(new int[]{0, 64, 0}).build())
                        .build())
                .snapshot(Snapshot.builder().build())
                .dayType(PlanDayType.WORK_DAY)
                .observationCutoff(new CivilDateTime(0L))
                .recentOutcomes(List.of())
                .demands(List.of())
                .surplus(List.of())
                .build();
        return new PendingPlanRequest(planning, capture, request);
    }

    private static UUID villagerId(int index) {
        return new UUID(0L, index);
    }

    private static List<UUID> villagerIds(int fromInclusive, int toExclusive) {
        List<UUID> ids = new ArrayList<>();
        for (int i = fromInclusive; i < toExclusive; i++) {
            ids.add(villagerId(i));
        }
        return ids;
    }

    private static String emptyPlanLine(UUID villagerId) {
        return "{\"villagerId\":\"" + villagerId + "\",\"plan\":{"
                + "\"sleep\":{\"bedtime\":\"21:00\",\"wakeTomorrow\":\"07:00\"},\"agenda\":[],\"situational\":[]}}";
    }

    private static String failureLine(UUID villagerId) {
        return "{\"villagerId\":\"" + villagerId + "\",\"failure\":{\"reasonCode\":\"DEADLINE_EXCEEDED\"}}";
    }

    private record PostedRequest(InferenceCapability capability,
                                 UUID requestId,
                                 PlanningBatchRequest request,
                                 Duration deadline,
                                 Consumer<String> onLine,
                                 FakeHandle handle) {

        List<UUID> villagerIds() {
            return this.request.villagers().stream().map(PlanningVillagerRequest::villagerId).toList();
        }

    }

    private static final class FakeHandle implements InferenceStreamHandle {

        private final CompletableFuture<Void> completion = new CompletableFuture<>();
        private boolean cancelled;

        void complete() {
            this.completion.complete(null);
        }

        @Override
        public void cancel() {
            this.cancelled = true;
        }

        @Override
        public CompletableFuture<Void> completion() {
            return this.completion;
        }

    }

    /**
     * Records every streaming post and hands back a handle the test completes by hand.
     */
    private static final class FakeInferenceTransport implements InferenceTransport {

        private final List<PostedRequest> posts = new ArrayList<>();
        private boolean completeBeforeReturning;

        @Override
        public InferenceStreamHandle postStreaming(InferenceCapability capability,
                                                   UUID requestId,
                                                   Object payload,
                                                   Duration deadline,
                                                   Consumer<String> onLine) {
            FakeHandle handle = new FakeHandle();
            if (this.completeBeforeReturning) {
                handle.complete();
            }
            this.posts.add(new PostedRequest(capability, requestId, assertInstanceOf(PlanningBatchRequest.class, payload),
                    deadline, onLine, handle));
            return handle;
        }

        @Override
        public String renderEnvelope(InferenceCapability capability, UUID requestId, Object payload, Duration deadline) {
            throw new UnsupportedOperationException("The PLAN request service never renders an envelope");
        }

        @Override
        public void close() {
            // Nothing to release
        }

    }

}
