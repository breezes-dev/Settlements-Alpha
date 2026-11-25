package dev.breezes.settlements.application.ai.persona;

import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceStreamHandle;
import dev.breezes.settlements.application.ai.inference.InferenceTransport;
import dev.breezes.settlements.application.ai.inference.persona.PersonaBatchRequest;
import dev.breezes.settlements.application.ai.inference.persona.PersonaRequestAssembler;
import dev.breezes.settlements.application.ai.inference.persona.PersonaVillagerRequest;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.personality.PersonalityStatus;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.attachments.VillagerPersonalityAttachment;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.CustomLog;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

/**
 * Requests and installs personas for loaded villagers, one batch at a time. Retry waits and batch backoff last only
 * for the server session.
 * <p>
 * The sweep, the drain, and {@link #shutdown()} run on the server thread, which alone touches every field here except
 * the arrival queue. Responses arrive on a transport thread, which only enqueues arrivals, the last of a batch being
 * its batch end. The server thread applies the batch's outcome when it drains that arrival, so no sweep sees a batch
 * as over before its villagers' arrivals are applied.
 */
@ServerScope
@CustomLog(topic = "inference")
public final class PersonaGenerationService {

    /**
     * How often loaded villagers are scanned for a pending persona.
     */
    public static final ClockTicks SWEEP_INTERVAL = ClockTicks.seconds(30);

    /**
     * Maximum batch size for sweeps, bounded by {@link PersonaBatchRequest#MAX_VILLAGERS}.
     */
    static final int MAX_BATCH_SIZE = 32;

    /**
     * Delay before a villager with a failed request is eligible for another request.
     */
    static final ClockTicks VILLAGER_RETRY_WAIT = ClockTicks.minutes(5);

    /**
     * Initial dispatch backoff when a batch delivers no personas.
     */
    static final ClockTicks BACKOFF_FLOOR = ClockTicks.seconds(10);

    /**
     * Maximum dispatch backoff after consecutive batches deliver no personas.
     */
    static final ClockTicks BACKOFF_CEILING = ClockTicks.seconds(600);

    private final PersonaRequestAssembler assembler;
    private final InferenceTransport transport;
    private final Duration requestDeadline;

    /**
     * Villager IDs reserved by the active batch, including villagers that have already received a result.
     */
    private final Set<UUID> inFlight = new HashSet<>();

    /**
     * Earliest retry tick for each villager with a recorded failure.
     */
    private final Map<UUID, Long> retryTickByVillagerId = new HashMap<>();

    /**
     * Queue through which callbacks hand off results to the server thread.
     */
    private final ConcurrentLinkedQueue<PersonaArrival> arrivals = new ConcurrentLinkedQueue<>();

    /**
     * Request ID of the current batch, retained until its completion is applied. Null means no batch is active.
     */
    @Nullable
    private UUID activeRequestId;

    private InferenceStreamHandle currentHandle = InferenceStreamHandle.noOp();

    @Nullable
    private PersonaBatchExchange currentExchange;

    /**
     * Most recent batch backoff duration in server ticks. Zero means the next backoff starts at the floor.
     * <p>
     * TODO: time the backoff on the monotonic wall clock, as PLAN's retry wait does, so a raised tick rate or
     *       /tick sprint does not multiply retries against an unreachable SIS.
     */
    private int currentBackoffTicks = 0;

    /**
     * Earliest server tick when dispatch is allowed by backoff.
     */
    private long nextDispatchTick = 0L;

    @Inject
    public PersonaGenerationService(@Nonnull PersonaRequestAssembler assembler,
                                    @Nonnull InferenceTransport transport,
                                    @Nonnull PersonaCapabilityConfig config) {
        this.assembler = assembler;
        this.transport = transport;
        this.requestDeadline = Duration.ofSeconds(config.requestDeadlineSeconds());
    }

    /**
     * Dispatches at most one batch for loaded villagers with a pending persona and no remaining retry wait.
     * <p>
     * Skips the supplied scan while a batch is active or dispatch is backed off.
     *
     * @param serverTick       the current server tick count
     * @param villagerSupplier supplies the loaded villagers to consider for the batch
     */
    public void sweep(long serverTick, @Nonnull Supplier<? extends Collection<BaseVillager>> villagerSupplier) {
        // The supplier can scan every loaded entity, so defer calling it until a batch can be dispatched.
        if (this.activeRequestId != null || serverTick < this.nextDispatchTick) {
            return;
        }

        this.retryTickByVillagerId.values().removeIf(retryTick -> retryTick <= serverTick);
        List<BaseVillager> due = new ArrayList<>();
        Set<UUID> dueIds = new HashSet<>();
        for (BaseVillager villager : villagerSupplier.get()) {
            if (due.size() >= MAX_BATCH_SIZE) {
                break;
            }
            // The scan can span levels, and repeated UUIDs would make responses ambiguous within a batch.
            if (this.inFlight.contains(villager.getUUID()) || this.retryTickByVillagerId.containsKey(villager.getUUID())
                    || dueIds.contains(villager.getUUID())) {
                continue;
            }
            if (VillagerPersonalityAttachment.read(villager).status() != PersonalityStatus.PENDING) {
                continue;
            }
            due.add(villager);
            dueIds.add(villager.getUUID());
        }

        if (due.isEmpty()) {
            return;
        }

        this.dispatchBatch(due);
    }

    private void dispatchBatch(@Nonnull List<BaseVillager> due) {
        List<PersonaVillagerRequest> villagers = new ArrayList<>(due.size());
        Set<UUID> batchIds = new LinkedHashSet<>();
        // Capture villager state here so the transport receives data it can use off the server thread.
        for (BaseVillager villager : due) {
            villagers.add(this.assembler.assemble(villager));
            batchIds.add(villager.getUUID());
        }

        // Validate the payload before changing dispatch state so a rejected payload leaves the service ready to retry.
        PersonaBatchRequest request = new PersonaBatchRequest(villagers);

        UUID requestId = UUID.randomUUID();
        PersonaBatchExchange exchange = new PersonaBatchExchange(requestId, batchIds, this.arrivals::offer);
        this.inFlight.addAll(batchIds);
        this.activeRequestId = requestId;
        this.currentExchange = exchange;

        InferenceStreamHandle handle = this.transport.postStreaming(InferenceCapability.PERSONA, requestId, request,
                this.requestDeadline, exchange::onLine);
        this.currentHandle = handle;

        log.debug("Persona batch {} dispatched: {} villager(s)", requestId, batchIds.size());
        handle.completion().thenRun(exchange::onComplete);
    }

    private void applyBatchEnded(@Nonnull PersonaArrival.BatchEnded ended, long serverTick) {
        // Match the request ID so a late completion cannot release another batch.
        if (!ended.requestId().equals(this.activeRequestId)) {
            return;
        }

        int releasedCount = this.inFlight.size();
        // Release all reservations together so a missing response cannot keep a villager out of future batches.
        this.inFlight.clear();
        this.activeRequestId = null;

        // A delivered persona counts even if its villager unloaded before it could be installed.
        if (ended.deliveredCount() > 0) {
            this.currentBackoffTicks = 0;
            this.nextDispatchTick = 0L;
            return;
        }

        this.currentBackoffTicks = this.currentBackoffTicks <= 0
                ? BACKOFF_FLOOR.getTicksAsInt()
                : Math.min(this.currentBackoffTicks * 2, BACKOFF_CEILING.getTicksAsInt());
        this.nextDispatchTick = serverTick + this.currentBackoffTicks;
        log.debug("Persona batch {} yielded no persona for {} villager(s); backing off {} ticks", ended.requestId(),
                releasedCount, this.currentBackoffTicks);
    }

    /**
     * Applies arrivals in enqueue order and records retry waits for failed villager requests. Installs a delivered
     * persona only for a loaded, living villager whose persona is still pending.
     */
    public void drain(@Nonnull MinecraftServer server) {
        PersonaArrival arrival;
        while ((arrival = this.arrivals.poll()) != null) {
            switch (arrival) {
                case PersonaArrival.Delivered delivered -> this.install(server, delivered);
                case PersonaArrival.Failed failed -> this.retryTickByVillagerId.put(failed.villagerId(),
                        server.getTickCount() + (long) VILLAGER_RETRY_WAIT.getTicksAsInt());
                case PersonaArrival.BatchEnded ended -> this.applyBatchEnded(ended, server.getTickCount());
            }
        }
    }

    private void install(@Nonnull MinecraftServer server, @Nonnull PersonaArrival.Delivered delivered) {
        // Resolve the current entity by UUID because the villager can unload while the request is in flight.
        BaseVillager villager = resolveVillager(server, delivered.villagerId());
        if (villager == null) {
            log.debug("Persona dropped, villager not loaded (entity: {})", delivered.villagerId());
            return;
        }

        if (VillagerPersonalityAttachment.read(villager).status() != PersonalityStatus.PENDING) {
            log.debug("Persona dropped, persona no longer pending (entity: {})", delivered.villagerId());
            return;
        }

        VillagerPersonalityAttachment.write(villager, delivered.personality());
        this.retryTickByVillagerId.remove(delivered.villagerId());
        log.debug("Persona installed (entity: {})", delivered.villagerId());
    }

    @Nullable
    private static BaseVillager resolveVillager(@Nonnull MinecraftServer server, @Nonnull UUID villagerId) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(villagerId);
            if (entity instanceof BaseVillager villager && villager.isAlive() && !villager.isRemoved()) {
                return villager;
            }
        }
        return null;
    }

    /**
     * Cancels the in-flight batch (if any) so the backend can free GPU resources, and clears all transient state. The
     * cancelled exchange enqueues nothing afterwards, and a batch end that still slips in matches no active batch.
     */
    public void shutdown() {
        // Cancel the exchange first so a completion callback triggered by aborting the stream skips failure handling.
        if (this.currentExchange != null) {
            this.currentExchange.cancel();
            this.currentExchange = null;
        }
        this.currentHandle.cancel();
        this.currentHandle = InferenceStreamHandle.noOp();
        this.arrivals.clear();
        this.retryTickByVillagerId.clear();
        this.inFlight.clear();
        this.activeRequestId = null;
        this.currentBackoffTicks = 0;
        this.nextDispatchTick = 0L;
    }

}
