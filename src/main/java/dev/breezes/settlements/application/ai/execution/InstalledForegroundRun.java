package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunDeadline;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * One started foreground action with the proposal it came from and the limits it must stop within, whose civil cap
 * can only move earlier. Its outcome is produced at most once.
 * <p>
 * The action itself is reachable only within this package, so code elsewhere can read the run's facts but cannot
 * drive its lifecycle.
 * <p>
 * Not thread-safe; use only on the server thread.
 */
public final class InstalledForegroundRun {

    @Getter
    private final ForegroundRunId id;

    @Getter
    private final ForegroundActionProposal proposal;

    @Getter(AccessLevel.PACKAGE)
    private final ForegroundAction action;

    @Getter
    private final long startedAtGameTime;

    @Getter
    private final CivilDateTime startedAt;

    /**
     * The limits the run must stop within, with any civil cap shortened so far.
     */
    @Getter(AccessLevel.PACKAGE)
    private ForegroundRunDeadline effectiveDeadline;
    private boolean ended;

    @Builder(access = AccessLevel.PACKAGE)
    InstalledForegroundRun(@Nonnull ForegroundRunId id,
                           @Nonnull ForegroundActionProposal proposal,
                           @Nonnull ForegroundAction action,
                           @Nonnull ClockTicks runCeiling,
                           @Nullable CivilDateTime civilCap,
                           long startedAtGameTime,
                           @Nonnull CivilDateTime startedAt) {
        this.id = id;
        this.proposal = proposal;
        this.action = action;
        this.startedAtGameTime = startedAtGameTime;
        this.startedAt = startedAt;
        ForegroundRunDeadline ceilingOnly = ForegroundRunDeadline.startingAt(startedAtGameTime, runCeiling);
        this.effectiveDeadline = civilCap == null ? ceilingOnly : ceilingOnly.withCivilCapNoLaterThan(civilCap);
    }

    /**
     * Returns the category the run's action works in.
     */
    public BehaviorCategory category() {
        return this.action.category();
    }

    /**
     * Returns whether the run's action admits interruption by situational work below emergency tier.
     */
    public boolean isInterruptible() {
        return this.action.isInterruptible();
    }

    /**
     * Moves the civil cap earlier when the given cap is earlier than the present one. A later cap changes nothing.
     */
    void shortenCivilCap(@Nonnull CivilDateTime cap) {
        this.effectiveDeadline = this.effectiveDeadline.withCivilCapNoLaterThan(cap);
    }

    /**
     * Marks the run ended and returns the catalog action's ending, or null for a non-catalog action.
     *
     * @param displacingBehaviorKey the displacing action's catalog key, or null when there is no such key.
     *                              Only allowed with DISPLACED_BY_ANOTHER_ACTION.
     * @throws IllegalStateException if the run already ended
     */
    @Nullable
    EndedAction end(@Nonnull ExecutionEndingReason endingReason,
                    @Nonnull CivilDateTime endedAt,
                    @Nullable BehaviorKey displacingBehaviorKey) {
        Validate.validState(!this.ended, "Foreground run %s already ended", this.id);
        this.ended = true;

        return this.proposal.endedActionAt(endingReason, this.startedAt, endedAt, displacingBehaviorKey);
    }

}
