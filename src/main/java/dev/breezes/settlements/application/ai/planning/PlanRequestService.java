package dev.breezes.settlements.application.ai.planning;

import dagger.Lazy;
import dev.breezes.settlements.application.ai.agenda.AgendaConfig;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceStreamHandle;
import dev.breezes.settlements.application.ai.inference.InferenceTransport;
import dev.breezes.settlements.application.ai.inference.plan.PlanCapabilityConfig;
import dev.breezes.settlements.application.ai.inference.plan.PlanningBatchRequest;
import dev.breezes.settlements.application.ai.inference.plan.PlanningConstraintsDTO;
import dev.breezes.settlements.application.ai.inference.plan.PlanningRequestCapture;
import dev.breezes.settlements.application.ai.inference.plan.PlanningVillagerRequest;
import dev.breezes.settlements.application.ai.inference.plan.PlanningWireTime;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.RepeatSequenceFilling;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedFillingChoice;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling.WeightedRandomFilling;
import dev.breezes.settlements.domain.ai.planning.Chronotype;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.shared.annotations.stylistic.VisibleForTesting;
import jakarta.inject.Inject;
import lombok.CustomLog;

import javax.annotation.Nonnull;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Assembles queued PLAN requests and sends them to SIS in batches in which each villager appears at most once, each
 * batch as one request over the shared inference transport.
 * <p>
 * Work is spread across server ticks. Each {@link #pump} call runs at most {@link #MAX_ASSEMBLIES_PER_PUMP} queued
 * assemblies and sends at most {@link #MAX_BATCHES_PER_PUMP} batches.
 * <p>
 * A batch is sent once it holds {@link #SUB_BATCH_SIZE} villagers, or once the oldest queued request has waited
 * {@link #SUB_BATCH_WINDOW_SECONDS}. A villager's second queued request goes into a later batch. A batch's responses
 * are applied by its {@link PlanBatchExchange}: a villager that SIS does not answer fails when the stream ends,
 * including when the request was refused, unroutable, or never sent for want of an endpoint.
 * <p>
 * Queueing, pumping, and {@link #cancelAll()} run on the server thread. Responses arrive on a transport thread.
 */
@ServerScope
@CustomLog(topic = "planning")
public final class PlanRequestService {

    /**
     * Most villagers coalesced into one PLAN request. Bounds payload size and how many villagers one failed
     * connection takes down; SIS owns actual concurrency.
     */
    static final int SUB_BATCH_SIZE = 20;

    /**
     * Longest a partial batch is held, in real seconds, before it is sent.
     */
    static final int SUB_BATCH_WINDOW_SECONDS = 3;

    /**
     * Most queued assemblies one pump call runs, whether or not they produce a request. Bounds the entity reads and
     * economy evaluation done on a single server tick.
     */
    static final int MAX_ASSEMBLIES_PER_PUMP = 5;

    /**
     * Most batches one pump call sends. Bounds the serialization and sending done on a single server tick.
     */
    static final int MAX_BATCHES_PER_PUMP = 1;

    /**
     * Marks {@link #windowOpenedNanos} while the queue is empty.
     */
    private static final long WINDOW_NOT_OPEN = -1L;

    // Resolved on the first send, so a world with every capability off never builds the HTTP client
    private final Lazy<InferenceTransport> transport;
    private final Duration requestDeadline;
    private final PlanningConstraintsDTO constraints;
    private final Deque<PlanRequestAssembly> dueAssemblies = new ArrayDeque<>();
    private final List<AssembledPlanRequest> queue = new ArrayList<>();
    // Reused by every batch scan so a tick with queued requests does not allocate a set
    private final Set<UUID> batchVillagerIds = new HashSet<>();
    // Written by the server thread and removed from on a transport thread when a stream ends
    private final Set<OpenBatch> openBatches = ConcurrentHashMap.newKeySet();
    private long windowOpenedNanos = WINDOW_NOT_OPEN;

    @Inject
    PlanRequestService(@Nonnull Lazy<InferenceTransport> transport,
                       @Nonnull PlanCapabilityConfig planConfig,
                       @Nonnull AgendaConfig agendaConfig) {
        this.transport = transport;
        this.requestDeadline = Duration.ofSeconds(planConfig.requestDeadlineSeconds());
        this.constraints = buildConstraints(agendaConfig);
    }

    /**
     * Queues the assembly of a request, to run on a later pump call.
     */
    void enqueue(@Nonnull PlanRequestAssembly assembly) {
        this.dueAssemblies.add(assembly);
    }

    /**
     * Runs the due work of one server tick: queued assemblies up to {@link #MAX_ASSEMBLIES_PER_PUMP}, then batches up
     * to {@link #MAX_BATCHES_PER_PUMP}. Allocates nothing while both queues are empty.
     *
     * @param nowNanos the caller's current monotonic wall-clock reading, which times the window of a partial batch
     */
    public void pump(long nowNanos) {
        // Check the assembled queue again because it can span ticks during a partial batch's window.
        if (!this.queue.isEmpty()) {
            this.queue.removeIf(request -> request.assembly().discardIfIneligible());
            if (this.queue.isEmpty()) {
                this.windowOpenedNanos = WINDOW_NOT_OPEN;
            }
        }
        for (int ran = 0; ran < MAX_ASSEMBLIES_PER_PUMP && !this.dueAssemblies.isEmpty(); ran++) {
            PlanRequestAssembly assembly = this.dueAssemblies.removeFirst();
            if (assembly.discardIfIneligible()) {
                continue;
            }
            this.assembleAndQueue(assembly, nowNanos);
        }

        int batchSize = SUB_BATCH_SIZE;
        long windowNanos = TimeUnit.SECONDS.toNanos(SUB_BATCH_WINDOW_SECONDS);
        for (int sent = 0; sent < MAX_BATCHES_PER_PUMP && !this.queue.isEmpty(); sent++) {
            if (!shouldFlush(this.countNextBatch(batchSize), batchSize, nowNanos, this.windowOpenedNanos, windowNanos)) {
                break;
            }
            this.flush(this.removeNextBatch(batchSize));
            // Requests left behind start waiting from this flush
            this.windowOpenedNanos = this.queue.isEmpty() ? WINDOW_NOT_OPEN : nowNanos;
        }
    }

    private void assembleAndQueue(PlanRequestAssembly assembly, long nowNanos) {
        PendingPlanRequest pending;
        try {
            pending = assembly.assembleRequest().get();
        } catch (RuntimeException exception) {
            DuePlanRequest due = assembly.due();
            log.error("Failed to assemble PLAN request (day: {}, generation: {})",
                    due.calendarDay(), due.generation().sequence(), exception);
            assembly.failIfPending();
            return;
        }

        this.queue.add(new AssembledPlanRequest(assembly, pending));
        if (this.windowOpenedNanos == WINDOW_NOT_OPEN) {
            this.windowOpenedNanos = nowNanos;
        }
    }

    /**
     * Drops every queued assembly and request without answering it, and cancels every batch in flight so that its
     * responses answer nobody.
     */
    public void cancelAll() {
        this.dueAssemblies.clear();
        this.queue.clear();
        this.windowOpenedNanos = WINDOW_NOT_OPEN;
        for (OpenBatch openBatch : this.openBatches) {
            // The exchange first, so a line delivered while the connection closes answers nobody
            openBatch.exchange().cancel();
            openBatch.handle().cancel();
        }
        this.openBatches.clear();
    }

    @VisibleForTesting
    int dueAssemblyCount() {
        return this.dueAssemblies.size();
    }

    @VisibleForTesting
    int queuedRequestCount() {
        return this.queue.size();
    }

    @VisibleForTesting
    int openBatchCount() {
        return this.openBatches.size();
    }

    /**
     * Returns the constraints every PLAN request advertises. Each limit is read from the rule that enforces it, and the
     * break is the agenda's configured minimum.
     */
    private static PlanningConstraintsDTO buildConstraints(AgendaConfig agendaConfig) {
        int breakMinutes = ClockTicks.seconds(agendaConfig.minimumBreakSeconds()).asGameTicks().getAsGameMinutesRoundedUp();
        return PlanningConstraintsDTO.builder()
                .maxAgendaBlocks(PlanningBundle.MAX_AGENDA_BLOCK_COUNT)
                .maxRepeatSequenceLength(RepeatSequenceFilling.MAX_SEQUENCE_LENGTH)
                .maxWeightedChoices(WeightedRandomFilling.MAX_CHOICE_COUNT)
                .maxChoiceWeight(WeightedFillingChoice.MAX_WEIGHT)
                .maxSituationalIntentions(PlanningBundle.MAX_SITUATIONAL_INTENTION_COUNT)
                .maxReasonCodePoints(AgendaInvocation.MAX_REASON_CODE_POINTS)
                .longestLatenessMinutes(AgendaBlock.LONGEST_MAX_LATENESS_MINUTES)
                .shortestAmbientMinutes(AmbientInvocation.SHORTEST_MINIMUM_GAME_MINUTES)
                .longestAmbientMinutes(AmbientInvocation.LONGEST_MINIMUM_GAME_MINUTES)
                .latestBedtime(PlanningWireTime.formatHalfHour(DaySleepSchedule.LATEST_BEDTIME))
                .latestWakeTomorrow(PlanningWireTime.formatHalfHour(DaySleepSchedule.LATEST_WAKE))
                .sleepOffsetRangeMinutes(Chronotype.WAKE_SLEEP_RANGE_MINUTES)
                .breakMinutes(breakMinutes)
                .build();
    }

    /**
     * Returns how many requests the next batch would hold, at most {@code batchSize}.
     */
    private int countNextBatch(int batchSize) {
        this.batchVillagerIds.clear();
        for (int i = 0; i < this.queue.size() && this.batchVillagerIds.size() < batchSize; i++) {
            this.batchVillagerIds.add(this.queue.get(i).pending().request().villagerId());
        }
        return this.batchVillagerIds.size();
    }

    /**
     * Removes and returns the oldest requests, in queue order, taking at most one per villager and at most
     * {@code batchSize} in all.
     */
    private List<PendingPlanRequest> removeNextBatch(int batchSize) {
        List<PendingPlanRequest> batch = new ArrayList<>(batchSize);
        this.batchVillagerIds.clear();
        int kept = 0;
        for (AssembledPlanRequest request : this.queue) {
            if (batch.size() < batchSize && this.batchVillagerIds.add(request.pending().request().villagerId())) {
                batch.add(request.pending());
            } else {
                this.queue.set(kept++, request);
            }
        }
        this.queue.subList(kept, this.queue.size()).clear();
        return batch;
    }

    private void flush(List<PendingPlanRequest> batch) {
        UUID requestId = UUID.randomUUID();
        Map<UUID, PlanningRequestCapture> capturesByVillagerId = new LinkedHashMap<>();
        Map<UUID, DailyPlanningState> planningByVillagerId = new LinkedHashMap<>();
        List<PlanningVillagerRequest> villagers = new ArrayList<>(batch.size());
        for (PendingPlanRequest pending : batch) {
            UUID villagerId = pending.request().villagerId();
            capturesByVillagerId.put(villagerId, pending.capture());
            planningByVillagerId.put(villagerId, pending.planning());
            villagers.add(pending.request());
        }

        PlanBatchExchange exchange = new PlanBatchExchange(requestId, capturesByVillagerId, planningByVillagerId);
        InferenceStreamHandle handle = this.transport.get().postStreaming(InferenceCapability.PLAN, requestId,
                new PlanningBatchRequest(this.constraints, villagers), this.requestDeadline, exchange::onLine);
        log.debug("Sent PLAN request {} for {} villager(s)", requestId, batch.size());

        // The handle can already be complete here, so the batch is registered before the callback that removes it
        OpenBatch openBatch = new OpenBatch(exchange, handle);
        this.openBatches.add(openBatch);
        handle.completion().thenRun(() -> {
            exchange.onComplete();
            this.openBatches.remove(openBatch);
        });
    }

    /**
     * Whether a batch holding {@code batchVillagerCount} villagers is due: it is full, or its window has elapsed. An
     * empty batch is never due.
     *
     * @param nowNanos          the caller's current monotonic reading
     * @param windowOpenedNanos the reading at which the batch's window opened
     * @param windowNanos       how long a partial batch may wait
     */
    @VisibleForTesting
    static boolean shouldFlush(int batchVillagerCount, int batchSize, long nowNanos, long windowOpenedNanos, long windowNanos) {
        if (batchVillagerCount <= 0) {
            return false;
        }
        if (batchVillagerCount >= batchSize) {
            return true;
        }
        return nowNanos - windowOpenedNanos >= windowNanos;
    }

    /**
     * A batch that has been sent and whose stream has not ended.
     */
    private record OpenBatch(PlanBatchExchange exchange, InferenceStreamHandle handle) {
    }

    private record AssembledPlanRequest(PlanRequestAssembly assembly, PendingPlanRequest pending) {
    }

}
