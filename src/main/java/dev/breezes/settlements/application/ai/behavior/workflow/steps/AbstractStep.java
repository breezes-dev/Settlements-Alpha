package dev.breezes.settlements.application.ai.behavior.workflow.steps;

import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.domain.ai.brain.ISettlementsBrainEntity;
import lombok.Getter;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Base behavior step with an optional per-entry timeout and separate entry and run resets.
 */
public abstract class AbstractStep<T extends ISettlementsBrainEntity> implements BehaviorStep<T> {

    /**
     * Sentinel value disabling the timeout.
     */
    public static final int NO_TIMEOUT = -1;

    @Getter
    private final String name;
    @Getter
    private final UUID uuid;

    private final int timeoutTicks;
    @Nullable
    private final StageKey timeoutTransition;
    private int elapsedTicks;

    /**
     * Creates a step with no timeout.
     *
     * @param name step name
     */
    protected AbstractStep(@Nonnull String name) {
        this(name, NO_TIMEOUT, null);
    }

    /**
     * Creates a step with an optional per-entry timeout.
     *
     * @param name              step name
     * @param timeoutTicks      maximum number of tick calls that may run step logic per entry;
     *                          non-positive values disable the timeout
     * @param timeoutTransition target stage on timeout, or null to fail; ignored when the timeout is disabled
     */
    protected AbstractStep(@Nonnull String name,
                           int timeoutTicks,
                           @Nullable StageKey timeoutTransition) {
        this.name = name;
        this.uuid = UUID.randomUUID();
        this.timeoutTicks = timeoutTicks;
        this.timeoutTransition = timeoutTransition;
        this.elapsedTicks = 0;
    }

    /**
     * Ticks this step, skipping {@link #doTick(BehaviorContext)} when the per-entry timeout is exceeded.
     *
     * @param context current behavior context
     * @return the step logic's result, or on timeout, the configured transition or a failure with code "timed out"
     */
    @Override
    public final StepResult tick(@Nonnull BehaviorContext<T> context) {
        this.elapsedTicks++;
        if (this.timeoutTicks > 0 && this.elapsedTicks > this.timeoutTicks) {
            // Exhausting the timeout does not mean the step completed successfully.
            return this.timeoutTransition != null
                    ? StepResult.transition(this.timeoutTransition)
                    : StepResult.fail("timed out");
        }
        return this.doTick(context);
    }

    /**
     * Performs one tick of subclass-specific behavior.
     */
    protected abstract StepResult doTick(@Nonnull BehaviorContext<T> context);

    /**
     * Restores the timeout budget and subclass entry state, preserving state retained across entries in the same run.
     */
    @Override
    public final void onEnter() {
        this.elapsedTicks = 0;
        this.doOnEnter();
    }

    /**
     * Restores entry state and state retained across entries for a fresh behavior run.
     */
    @Override
    public final void reset() {
        this.onEnter();
        this.doReset();
    }

    /**
     * Resets subclass entry state without clearing state retained across entries in the same run.
     * The timeout budget is already restored. The default implementation does nothing.
     */
    protected void doOnEnter() {
    }

    /**
     * Resets subclass state retained across entries in a behavior run, after {@link #doOnEnter()} completes.
     * The default implementation does nothing.
     */
    protected void doReset() {
    }

}
