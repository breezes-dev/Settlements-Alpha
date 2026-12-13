package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.time.ClockTicks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Random;

/**
 * Gap-filling state for one activated agenda block.
 * <p>
 * Every evaluation that starts nothing begins a skip pause, so an empty or entirely unavailable pool is never
 * re-evaluated on consecutive ticks. At most one pick is held at a time, and reports from any other pick are ignored.
 * <p>
 * Hot path: {@link #proposalAt} and {@link #endElapsedAmbientPause} allocate nothing unless a pick is made.
 */
final class GapFillingProgress {

    private static final long NONE = Long.MIN_VALUE;
    private static final int MINIMUM_SKIP_EXTRA_TICKS = ClockTicks.seconds(10).getTicksAsInt();
    private static final int MAXIMUM_SKIP_EXTRA_TICKS = ClockTicks.seconds(30).getTicksAsInt();

    private final GapFillingPlan plan;
    private final long blockEndDayTime;
    private final ClockTicks minimumBreak;
    private final Random random;
    private final int installationSerial;

    /**
     * Index of the repeat-sequence entry to offer next; unused by the other modes.
     */
    private int cycleIndex;
    private long skipStartGameTime = NONE;
    private int skipExtraTicks;
    private long ambientEndGameTime = NONE;

    @Nullable
    private ForegroundActionProposal.Planned heldPick;
    private int heldEntryIndex;
    private boolean heldPickStarted;
    private long heldPickId;
    private long lastIssuedPickId;

    GapFillingProgress(@Nonnull GapFillingPlan plan,
                       long blockEndDayTime,
                       @Nonnull ClockTicks minimumBreak,
                       @Nonnull Random random,
                       int installationSerial) {
        this.plan = plan;
        this.blockEndDayTime = blockEndDayTime;
        this.minimumBreak = minimumBreak;
        this.random = random;
        this.installationSerial = installationSerial;
    }

    /**
     * Returns the held pick, choosing one when none is held and no pause holds filler back. Returns null when the
     * chosen entry is an ambient request, which begins a pause instead, and when nothing starts.
     * <p>
     * Repeated calls return the same proposal until its occurrence reports or it stops fitting. A held pick that no
     * longer fits is dropped as a skip.
     *
     * @param gameTime current simulation time, in ticks
     * @param dayTime  current civil time, in world day-time ticks
     */
    @Nullable
    ForegroundActionProposal.Planned proposalAt(long gameTime, long dayTime) {
        if (this.plan.mode() == AgendaGapFillingMode.AMBIENT
                || this.ambientEndGameTime != NONE
                || (this.heldPick != null && this.heldPickStarted)
                || this.isSkipPauseActive(gameTime)) {
            return null;
        }

        if (this.heldPick != null) {
            if (this.fits(this.heldEntryIndex, dayTime)) {
                return this.heldPick;
            }

            this.heldPick = null;
            this.skipEntry(gameTime);
            return null;
        }

        return this.evaluate(gameTime, dayTime);
    }

    /**
     * Ends a running ambient pause once its end time is reached. The pause ends at its own end time, whenever it is
     * observed, and adds no break before the next evaluation.
     */
    void endElapsedAmbientPause(long gameTime) {
        if (this.ambientEndGameTime != NONE && gameTime >= this.ambientEndGameTime) {
            this.ambientEndGameTime = NONE;
            this.advanceCycle();
        }
    }

    /**
     * Closes the block: drops an unstarted pick without an outcome and ends a running ambient pause. A started pick
     * keeps running.
     */
    void endBlock() {
        if (!this.heldPickStarted) {
            this.heldPick = null;
        }
        this.ambientEndGameTime = NONE;
    }

    /**
     * Marks the pick started. Ignored unless the pick is the held one.
     */
    void markPickStarted(long pickId) {
        if (this.heldPick != null && pickId == this.heldPickId) {
            this.heldPickStarted = true;
        }
    }

    /**
     * Finishes the pick. A failed start is a skip; a pick that started and ended advances the cycle with no pause of
     * its own. Ignored unless the pick is the held one.
     */
    void markPickEnded(long pickId, boolean failedToStart, long gameTime) {
        if (this.heldPick == null || pickId != this.heldPickId) {
            return;
        }

        this.heldPick = null;
        this.heldPickStarted = false;
        if (failedToStart) {
            this.skipEntry(gameTime);
        } else {
            this.advanceCycle();
        }
    }

    private boolean isSkipPauseActive(long gameTime) {
        return this.skipStartGameTime != NONE
                && gameTime < this.skipStartGameTime + this.minimumBreak.getTicks() + this.skipExtraTicks;
    }

    private boolean fits(int entryIndex, long dayTime) {
        return dayTime + this.plan.fitRequirementTicks(entryIndex) <= this.blockEndDayTime;
    }

    @Nullable
    private ForegroundActionProposal.Planned evaluate(long gameTime, long dayTime) {
        int entryIndex = this.plan.mode() == AgendaGapFillingMode.REPEAT_SEQUENCE
                ? this.cycleIndex
                : this.drawWeightedEntry(dayTime);
        if (entryIndex < 0 || !this.fits(entryIndex, dayTime)) {
            this.skipEntry(gameTime);
            return null;
        }

        if (this.plan.entry(entryIndex) instanceof AmbientInvocation) {
            this.ambientEndGameTime = gameTime + this.plan.fitRequirementTicks(entryIndex);
            return null;
        }

        this.lastIssuedPickId++;
        this.heldEntryIndex = entryIndex;
        this.heldPickId = this.lastIssuedPickId;
        this.heldPickStarted = false;
        this.heldPick = new ForegroundActionProposal.Planned((BehaviorInvocation) this.plan.entry(entryIndex),
                ExecutionOrigin.PLANNED_GAP_FILLING, new GapFillingOccurrence(this, this.heldPickId), this.installationSerial);
        return this.heldPick;
    }

    /**
     * Returns the entry drawn by weight among those that fit, or -1 when none fits.
     */
    private int drawWeightedEntry(long dayTime) {
        int totalWeight = 0;
        for (int entryIndex = 0; entryIndex < this.plan.entryCount(); entryIndex++) {
            if (this.fits(entryIndex, dayTime)) {
                totalWeight += this.plan.weight(entryIndex);
            }
        }
        if (totalWeight == 0) {
            return -1;
        }

        int remaining = this.random.nextInt(totalWeight);
        for (int entryIndex = 0; entryIndex < this.plan.entryCount(); entryIndex++) {
            if (this.fits(entryIndex, dayTime)) {
                remaining -= this.plan.weight(entryIndex);
                if (remaining < 0) {
                    return entryIndex;
                }
            }
        }

        throw new IllegalStateException("Weighted draw fell outside the total weight of the fitting choices");
    }

    private void skipEntry(long gameTime) {
        this.advanceCycle();
        this.skipStartGameTime = gameTime;
        // A positive minimum extra keeps the skip pause longer than the minimum break however that is configured
        this.skipExtraTicks = MINIMUM_SKIP_EXTRA_TICKS
                + this.random.nextInt(MAXIMUM_SKIP_EXTRA_TICKS - MINIMUM_SKIP_EXTRA_TICKS + 1);
    }

    private void advanceCycle() {
        if (this.plan.mode() == AgendaGapFillingMode.REPEAT_SEQUENCE) {
            this.cycleIndex = (this.cycleIndex + 1) % this.plan.entryCount();
        }
    }

}
