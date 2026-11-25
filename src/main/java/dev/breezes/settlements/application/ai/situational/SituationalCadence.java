package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.execution.CadenceMark;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The waits a situational rule imposes on itself, read from one behavior's cadence facts.
 * <p>
 * A repetition spacing holds the rule back after the behavior's effect, or after its run ended. A failed-attempt
 * throttle holds it back after an attempt failed. A declaration has a spacing, a throttle, or both, except NONE, which
 * has neither. Both are separate from the rule's probe interval.
 * <p>
 * Instances are immutable.
 */
public final class SituationalCadence {

    /**
     * The declaration of a rule that imposes no wait.
     */
    public static final SituationalCadence NONE = new SituationalCadence(null, null, null, null);

    @Nullable
    private final BehaviorKey behaviorKey;

    // The fact kind the repetition spacing counts from; null exactly when no spacing is declared
    @Nullable
    private final CadenceFactKind repetitionSpacingAnchor;

    @Nullable
    private final ClockTicksRange repetitionSpacing;

    @Nullable
    private final ClockTicksRange failedAttemptThrottle;

    private SituationalCadence(@Nullable BehaviorKey behaviorKey,
                               @Nullable CadenceFactKind repetitionSpacingAnchor,
                               @Nullable ClockTicksRange repetitionSpacing,
                               @Nullable ClockTicksRange failedAttemptThrottle) {
        this.behaviorKey = behaviorKey;
        this.repetitionSpacingAnchor = repetitionSpacingAnchor;
        this.repetitionSpacing = repetitionSpacing;
        this.failedAttemptThrottle = failedAttemptThrottle;
    }

    /**
     * Declares a repetition spacing counted from the moment the behavior committed its effect. Presentation that
     * continues after the effect does not delay the end of the wait.
     */
    public static SituationalCadence spacedFromEffect(@Nonnull BehaviorKey behaviorKey, @Nonnull ClockTicksRange spacing) {
        return spaced(behaviorKey, CadenceFactKind.EFFECT_COMMITTED, spacing);
    }

    /**
     * Declares a repetition spacing counted from the end of the behavior's latest started run, whatever the reason it
     * ended.
     */
    public static SituationalCadence spacedFromRunEnd(@Nonnull BehaviorKey behaviorKey, @Nonnull ClockTicksRange spacing) {
        return spaced(behaviorKey, CadenceFactKind.RUN_ENDED, spacing);
    }

    /**
     * Declares only a failed-attempt throttle, so no wait follows an effect or a run ending.
     */
    public static SituationalCadence throttledAfterFailedAttempts(@Nonnull BehaviorKey behaviorKey,
                                                                  @Nonnull ClockTicksRange throttle) {
        Validate.notNull(behaviorKey, "Situational cadence behavior key must not be null");
        Validate.notNull(throttle, "Situational cadence failed-attempt throttle must not be null");

        return new SituationalCadence(behaviorKey, null, null, throttle);
    }

    private static SituationalCadence spaced(BehaviorKey behaviorKey, CadenceFactKind anchor, ClockTicksRange spacing) {
        Validate.notNull(behaviorKey, "Situational cadence behavior key must not be null");
        Validate.notNull(spacing, "Situational cadence repetition spacing must not be null");

        return new SituationalCadence(behaviorKey, anchor, spacing, null);
    }

    /**
     * Returns this declaration with a failed-attempt throttle added.
     *
     * @throws IllegalStateException if this is NONE or already declares a throttle
     */
    public SituationalCadence withFailedAttemptThrottle(@Nonnull ClockTicksRange throttle) {
        Validate.notNull(throttle, "Situational cadence failed-attempt throttle must not be null");
        Validate.validState(this.behaviorKey != null, "NONE names no behavior to throttle; use throttledAfterFailedAttempts");
        Validate.validState(this.failedAttemptThrottle == null,
                "Situational cadence for %s already declares a failed-attempt throttle", this.behaviorKey);

        return new SituationalCadence(this.behaviorKey, this.repetitionSpacingAnchor, this.repetitionSpacing, throttle);
    }

    /**
     * Returns whether a declared wait has not ended at the given time. A wait ends once the time since its latest mark
     * reaches the length that mark's variation picks from the wait's range. Always false for {@link #NONE}.
     *
     * @param facts    the villager's cadence facts
     * @param gameTime current simulation time, in ticks
     */
    public boolean isWaiting(@Nonnull BehaviorCadenceFacts facts, long gameTime) {
        if (this.behaviorKey == null) {
            return false;
        }

        if (this.repetitionSpacingAnchor != null && this.repetitionSpacing != null
                && isWaitingOn(facts.latest(this.behaviorKey, this.repetitionSpacingAnchor), this.repetitionSpacing, gameTime)) {
            return true;
        }

        return this.failedAttemptThrottle != null
                && isWaitingOn(facts.latest(this.behaviorKey, CadenceFactKind.ATTEMPT_FAILED), this.failedAttemptThrottle, gameTime);
    }

    private static boolean isWaitingOn(@Nullable CadenceMark mark, ClockTicksRange length, long gameTime) {
        return mark != null && gameTime - mark.gameTime() < length.ticksAtFraction(mark.variation());
    }

}
