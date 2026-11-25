package dev.breezes.settlements.application.ai.socialcue;

import dev.breezes.settlements.domain.ai.observation.ObservationBuffer;
import dev.breezes.settlements.domain.world.location.Location;
import lombok.Getter;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-villager runtime state for social-cue arbitration and perception.
 */
@Getter
public final class SocialCueRuntimeState {

    @Nullable
    private SocialCue activeCue;
    @Nullable
    private SocialCueCatalogEntry activeCueEntry;
    private int nextStepIndex;
    private long cueStartGameTime;

    /**
     * Target requested by the active cue's gaze step, or null when no target is set.
     */
    @Nullable
    private Location gazeLookTarget;

    /**
     * Game tick at which each cue key's cooldown ends.
     */
    private final Map<String, Long> cueCooldowns;

    /**
     * Game tick at which each target's cooldown ends, keyed by UUID.
     */
    private final Map<UUID, Long> targetCooldowns;

    /**
     * Game tick at which the next catalog admission scan becomes due.
     */
    private long nextAdmissionScanTick;

    /**
     * Game tick at which the lane-wide quiet period ends.
     */
    private long laneQuietUntil;

    /**
     * Sequence cursor for the event log; initialized and reset to zero.
     */
    private long lastSeenSeq;

    /**
     * Whether the admission scan's initial phase is set.
     */
    private boolean admissionScanInitialized;

    /**
     * Buffer for observations collected during this villager's perception pass.
     */
    private final ObservationBuffer observationBuffer;

    /**
     * Creates state with the default observation buffer capacity.
     */
    public SocialCueRuntimeState() {
        this(ObservationBuffer.DEFAULT_CAPACITY);
    }

    /**
     * Creates state with the supplied observation buffer capacity.
     *
     * @param observationBufferCapacity maximum observations held during a perception pass
     * @throws IllegalArgumentException if observationBufferCapacity is not positive
     */
    public SocialCueRuntimeState(int observationBufferCapacity) {
        this.cueCooldowns = new HashMap<>();
        this.targetCooldowns = new HashMap<>();
        this.observationBuffer = new ObservationBuffer(observationBufferCapacity);
        this.reset();
    }

    /**
     * Returns whether a cue is active.
     */
    public boolean isCueActive() {
        return this.activeCue != null;
    }

    /**
     * Starts a cue at the supplied simulation time, resetting its progress and gaze target.
     *
     * @param cue      cue to activate
     * @param entry    catalog entry associated with the cue, or null when none applies
     * @param gameTime simulation time when the cue starts, in ticks
     */
    public void start(@Nonnull SocialCue cue, @Nullable SocialCueCatalogEntry entry, long gameTime) {
        this.activeCue = cue;
        this.activeCueEntry = entry;
        this.nextStepIndex = 0;
        this.cueStartGameTime = gameTime;
        this.gazeLookTarget = null;
    }

    /**
     * Increments the index of the next cue step.
     */
    public void advance() {
        this.nextStepIndex++;
    }

    /**
     * Sets or clears the gaze target.
     *
     * @param location target to store, or null to clear it
     */
    public void setGazeLookTarget(@Nullable Location location) {
        this.gazeLookTarget = location;
    }

    /**
     * Returns the active cue's catalog entry, or null when no catalog entry is associated with it.
     */
    @Nullable
    public SocialCueCatalogEntry getActiveCueEntry() {
        return this.activeCueEntry;
    }

    /**
     * Marks the admission scan's initial phase as set.
     */
    public void markAdmissionScanInitialized() {
        this.admissionScanInitialized = true;
    }

    /**
     * Cancels the active cue without changing its per-key or per-target cooldowns.
     */
    public void cancelActiveCue() {
        // Cancellation is an interruption, so it must not apply the cooldown reserved for completion
        this.activeCue = null;
        this.activeCueEntry = null;
        this.nextStepIndex = 0;
        this.gazeLookTarget = null;
    }

    /**
     * Finishes the active cue using its base cooldown. Use {@link #finish(long, long)} to
     * supply a different cooldown duration.
     *
     * @param gameTime current simulation time, in ticks
     */
    public void finish(long gameTime) {
        long baseCooldownTicks = this.activeCue != null ? this.activeCue.getCooldown().getTicks() : 0L;
        this.finish(gameTime, baseCooldownTicks);
    }

    /**
     * Finishes the active cue using the supplied cooldown duration. Records a cue cooldown only when a cue is active.
     *
     * @param gameTime      current simulation time, in ticks
     * @param cooldownTicks cooldown duration to record for the active cue, in ticks
     */
    public void finish(long gameTime, long cooldownTicks) {
        if (this.activeCue != null) {
            this.cueCooldowns.put(this.activeCue.getKey(), gameTime + cooldownTicks);
        }

        this.activeCue = null;
        this.activeCueEntry = null;
        this.nextStepIndex = 0;
        this.gazeLookTarget = null;

        this.targetCooldowns.entrySet().removeIf(e -> e.getValue() <= gameTime);
    }

    /**
     * Returns whether the cue key is on cooldown at the given game time.
     *
     * @param cueKey   cue key to check
     * @param gameTime current simulation time, in ticks
     */
    public boolean isCueOnCooldown(String cueKey, long gameTime) {
        Long expiry = this.cueCooldowns.get(cueKey);
        return expiry != null && gameTime < expiry;
    }

    /**
     * Returns whether the target is on cooldown at the given game time.
     *
     * @param targetId target UUID to check
     * @param gameTime current simulation time, in ticks
     */
    public boolean isTargetOnCooldown(UUID targetId, long gameTime) {
        Long expiry = this.targetCooldowns.get(targetId);
        return expiry != null && gameTime < expiry;
    }

    /**
     * Starts a cooldown for the target at the given game time.
     *
     * @param targetId      target UUID
     * @param gameTime      current simulation time, in ticks
     * @param cooldownTicks cooldown duration, in ticks
     */
    public void recordTargetGreeted(UUID targetId, long gameTime, long cooldownTicks) {
        this.targetCooldowns.put(targetId, gameTime + cooldownTicks);
    }

    /**
     * Sets the end of the lane-wide quiet period.
     *
     * @param tick exclusive end of the quiet period, in simulation ticks
     */
    public void markLaneQuietUntil(long tick) {
        this.laneQuietUntil = tick;
    }

    /**
     * Returns whether the given game time is before the end of the lane-wide quiet period.
     */
    public boolean isLaneQuiet(long gameTime) {
        return gameTime < this.laneQuietUntil;
    }

    /**
     * Starts a per-key cooldown for a cue that did not fire, without changing the active cue.
     *
     * @param cueKey        cue key
     * @param gameTime      current simulation time, in ticks
     * @param cooldownTicks cooldown duration, in ticks
     */
    public void recordCueDeclined(String cueKey, long gameTime, long cooldownTicks) {
        this.cueCooldowns.put(cueKey, gameTime + cooldownTicks);
    }

    /**
     * Sets the game tick at which the next catalog admission scan becomes due.
     *
     * @param gameTick due game tick
     */
    public void scheduleNextAdmissionScan(long gameTick) {
        this.nextAdmissionScanTick = gameTick;
    }

    /**
     * Sets the event sequence cursor. Events at or below this sequence are treated as already processed.
     *
     * @param currentBusSeq sequence cursor to store
     */
    public void seedCursor(long currentBusSeq) {
        this.lastSeenSeq = currentBusSeq;
    }

    /**
     * Sets the event sequence cursor to the last sequence processed.
     *
     * @param newSeq last processed event sequence
     */
    public void advanceCursor(long newSeq) {
        this.lastSeenSeq = newSeq;
    }

    /**
     * Resets cue execution, cooldowns, admission timing, and the event cursor.
     */
    public void reset() {
        this.activeCue = null;
        this.activeCueEntry = null;
        this.nextStepIndex = 0;
        this.cueStartGameTime = 0L;
        this.gazeLookTarget = null;
        this.cueCooldowns.clear();
        this.targetCooldowns.clear();
        this.nextAdmissionScanTick = 0L;
        this.laneQuietUntil = 0L;
        this.lastSeenSeq = 0L;
        this.admissionScanInitialized = false;
    }

}
