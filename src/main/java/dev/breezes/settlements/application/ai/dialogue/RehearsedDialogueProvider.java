package dev.breezes.settlements.application.ai.dialogue;

import dev.breezes.settlements.application.ai.inference.InferenceStreamHandle;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.util.RandomUtil;
import lombok.CustomLog;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Provides ambient dialogue from pre-generated utterance packs stored per villager.
 * <p>
 * Call sampling and sweep control methods on the server thread. Pack installation can run concurrently.
 */
@CustomLog(topic = "inference")
public final class RehearsedDialogueProvider implements DialogueProvider {

    private final DialogueProvider fallback;
    private final MonologueRequestService monologueRequestService;

    /**
     * Installed occasion packs keyed by villager UUID. Depleting a pack leaves its occasion in the map.
     */
    private final ConcurrentHashMap<UUID, Map<Occasion, UtterancePack>> packs;

    /**
     * Generation identifier for sweep results. Advancing it invalidates the previous generation.
     */
    private final AtomicLong sweepEpoch;

    /**
     * The registered sweep handle, or the no-op handle when no request is registered.
     */
    private final AtomicReference<InferenceStreamHandle> inflightHandle;

    RehearsedDialogueProvider(DialogueProvider fallback, MonologueRequestService monologueRequestService) {
        this.fallback = fallback;
        this.monologueRequestService = monologueRequestService;
        this.packs = new ConcurrentHashMap<>();
        this.sweepEpoch = new AtomicLong(0L);
        this.inflightHandle = new AtomicReference<>(InferenceStreamHandle.noOp());
    }

    /**
     * Draws and consumes a rehearsed line for the villager's requested occasion.
     *
     * @param villagerUuid the speaking villager's UUID
     * @param context      the dialogue context, including the requested occasion
     * @return the drawn line if available, otherwise the fallback provider's result, which may be empty
     */
    @Override
    public Optional<DialogueLine> sampleAmbientLine(@Nonnull UUID villagerUuid, @Nonnull DialogueContext context) {
        Map<Occasion, UtterancePack> villagerPacks = this.packs.get(villagerUuid);
        if (villagerPacks == null) {
            return this.fallback.sampleAmbientLine(villagerUuid, context);
        }

        UtterancePack pack = villagerPacks.get(context.getOccasion());
        if (pack == null || pack.isEmpty()) {
            return this.fallback.sampleAmbientLine(villagerUuid, context);
        }

        return pack.drawLine().map(DialogueLine::literal)
                .or(() -> this.fallback.sampleAmbientLine(villagerUuid, context));
    }

    /**
     * Starts an asynchronous pack sweep only if a supplied villager {@link #needsRefresh(UUID) needs a refresh}.
     * Starting a sweep cancels the active request, if any. Villagers can use new packs before the sweep finishes.
     *
     * @param villagers the loaded villagers to consider for new packs
     */
    @Override
    public void runEveningPackSweep(Collection<BaseVillager> villagers) {
        List<BaseVillager> due = villagers.stream()
                .filter(v -> this.needsRefresh(v.getUUID()))
                .toList();

        if (due.isEmpty()) {
            log.debug("Evening sweep: all {} villager(s) already have full packs, skipping backend call", villagers.size());
            return;
        }

        long epoch = this.rotateSweepHandle(InferenceStreamHandle.noOp());
        log.debug("Evening sweep: requesting packs for {} villager(s) (epoch {})", due.size(), epoch);

        InferenceStreamHandle handle = this.monologueRequestService.requestPacksStreaming(
                due, pack -> this.installOnePack(epoch, pack));
        this.inflightHandle.set(handle);

        handle.completion().thenRun(() -> {
            // An older request can finish during a newer sweep. Clear only this request's handle.
            this.inflightHandle.compareAndSet(handle, InferenceStreamHandle.noOp());
            log.debug("Evening sweep epoch {} completed", epoch);
        });
    }

    /**
     * Atomically replaces a villager's set of occasion packs with the nonempty packs in a sweep result.
     * Installation requires a matching sweep epoch and at least one line in the result.
     *
     * @param epoch the epoch of the sweep that produced the result
     * @param pack  the result for one villager
     */
    void installOnePack(long epoch, VillagerPack pack) {
        // Cancellation can race with delivery, so only the current sweep should publish packs.
        if (epoch != this.sweepEpoch.get()) {
            return;
        }

        Map<Occasion, UtterancePack> occasionPacks = new HashMap<>();
        for (Map.Entry<Occasion, List<String>> entry : pack.getLinesByOccasion().entrySet()) {
            if (!entry.getValue().isEmpty()) {
                occasionPacks.put(entry.getKey(), new UtterancePack(entry.getValue(), RandomUtil.RANDOM));
            }
        }

        if (!occasionPacks.isEmpty()) {
            this.packs.put(pack.getVillagerId(), occasionPacks);
        }
    }

    /**
     * Invalidates the current sweep epoch and cancels the active request, if any.
     */
    @Override
    public void cancelInflightSweep() {
        this.rotateSweepHandle(InferenceStreamHandle.noOp());
    }

    /**
     * Removes the villager's stored rehearsed packs and forwards the eviction to the fallback provider.
     */
    @Override
    public void evict(@Nonnull UUID villagerUuid) {
        this.packs.remove(villagerUuid);
        this.fallback.evict(villagerUuid);
    }

    /**
     * Returns true if the villager has no installed packs or any installed occasion has run out of lines.
     */
    boolean needsRefresh(UUID villagerUuid) {
        Map<Occasion, UtterancePack> villagerPacks = this.packs.get(villagerUuid);
        if (villagerPacks == null) {
            return true;
        }

        // A villager may rehearse a subset of occasions. Reuse its packs while each has lines to avoid another request.
        for (UtterancePack pack : villagerPacks.values()) {
            if (pack.isEmpty()) {
                return true;
            }
        }

        return false;
    }

    /**
     * Registers the new sweep handle and cancels the previous request.
     *
     * @param newHandle the handle to register
     * @return the advanced sweep epoch
     */
    long rotateSweepHandle(InferenceStreamHandle newHandle) {
        // Invalidate the old sweep first so callbacks entering during cancellation see the new epoch.
        long epoch = this.sweepEpoch.incrementAndGet();
        InferenceStreamHandle previous = this.inflightHandle.getAndSet(newHandle);

        previous.cancel();

        return epoch;
    }

    /**
     * Returns true if the fallback provider is enabled or any rehearsed packs are stored.
     * Stored packs count even after their lines are exhausted.
     */
    @Override
    public boolean isEnabled() {
        return this.fallback.isEnabled() || !this.packs.isEmpty();
    }

    @Override
    public boolean supportsRehearsedDialogSweep() {
        return true;
    }

}
