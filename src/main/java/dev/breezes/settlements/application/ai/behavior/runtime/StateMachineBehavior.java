package dev.breezes.settlements.application.ai.behavior.runtime;

import dev.breezes.settlements.application.ai.behavior.teardown.TeardownObligation;
import dev.breezes.settlements.application.ai.behavior.workflow.staged.StagedStep;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorCadenceReports;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorContext;
import dev.breezes.settlements.application.ai.behavior.workflow.state.BehaviorState;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.BehaviorStateType;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.look.LookQueries;
import dev.breezes.settlements.application.ai.behavior.workflow.state.registry.outcomes.BehaviorDeedLedger;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StageKey;
import dev.breezes.settlements.application.ai.behavior.workflow.steps.StepResult;
import dev.breezes.settlements.domain.ai.brain.ISettlementsBrainEntity;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ITickable;
import dev.breezes.settlements.domain.time.Tickable;
import dev.breezes.settlements.shared.logging.ILogger;
import dev.breezes.settlements.shared.util.crash.CrashUtil;
import dev.breezes.settlements.shared.util.crash.report.BehaviorConfigurationCrashReport;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public abstract class StateMachineBehavior<T extends Entity & ISettlementsBrainEntity> extends AbstractBehavior<T>
        implements ProducesBehaviorOutcome {

    @Nullable
    private StagedStep<T> controlStep;
    @Nullable
    private StageKey expectedEndStage;
    @Nullable
    private BehaviorContext<T> context;
    @Nullable
    private BehaviorDeedLedger lastDeeds;
    private BehaviorLifecycleResult lastLifecycleResult;

    private final ITickable lookControlCooldown;

    /**
     * Pending reports survive the end of the run, when its context is discarded.
     */
    private final BehaviorCadenceReports cadenceReports = new BehaviorCadenceReports();

    protected StateMachineBehavior(@Nonnull ILogger log) {
        super(log);
        this.lookControlCooldown = Tickable.staggered(ClockTicks.of(10));
        this.lastLifecycleResult = BehaviorLifecycleResult.clean();
    }

    protected final void initializeStateMachine(@Nonnull StagedStep<T> controlStep,
                                                @Nonnull StageKey expectedEndStage) {
        if (this.controlStep != null || this.expectedEndStage != null) {
            crashInvalidConfiguration("StateMachineBehavior for '%s' was initialized more than once"
                    .formatted(this.getClass().getSimpleName()));
        }
        this.controlStep = controlStep;
        this.expectedEndStage = expectedEndStage;
    }

    @Override
    public final void doStart(@Nonnull Level world,
                              @Nonnull T entity) {
        this.requireInitialized();

        this.context = new BehaviorContext<>(entity, this.cadenceReports);
        this.lastDeeds = null;
        this.lastLifecycleResult = BehaviorLifecycleResult.clean();
        this.onBehaviorStart(world, entity, this.context);
        this.controlStep.reset();
    }

    @Override
    public final void tickBehavior(int delta,
                                   @Nonnull Level world,
                                   @Nonnull T entity) {
        this.requireInitialized();

        BehaviorContext<T> context = this.requireContext();
        if (!this.preTickGuard(delta, world, entity, context)) {
            // A failed guard stops the run without counting as a failed attempt
            throw new StopBehaviorException("Behavior '%s' pre-tick guard failed".formatted(this.getClass().getSimpleName()));
        }

        StepResult result = this.controlStep.tick(context);
        if (this.lookControlCooldown.tickCheckAndReset(1) && this.shouldLookAtActiveTarget()) {
            LookQueries.resolveLookLocation(context).ifPresent(entity::lookAt);
        }
        this.handleStepResult(result, this.expectedEndStage, this.getClass().getSimpleName());
    }

    @Override
    public final void doStop(@Nonnull Level world,
                             @Nonnull T entity) {
        this.requireInitialized();

        try {
            this.onBehaviorStop(world, entity);
        } finally {
            if (this.context != null) {
                this.lastDeeds = this.context.getState(BehaviorStateType.BEHAVIOR_OUTCOME, BehaviorDeedLedger.class)
                        .orElse(null);
                this.context.getTeardownScope().teardownAll(this.context.getLevel());
            }
            this.context = null;
            this.controlStep.reset();
        }
    }

    protected void onBehaviorStart(@Nonnull Level world,
                                   @Nonnull T entity,
                                   @Nonnull BehaviorContext<T> context) {
    }

    protected void onBehaviorStop(@Nonnull Level world,
                                  @Nonnull T entity) {
    }

    protected Optional<String> getCurrentStageLabel() {
        if (this.controlStep == null || this.controlStep.getCurrentStage() == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(this.controlStep.getCurrentStage().name());
    }

    /**
     * The requested state of the current run, available through the stop hook. Empty when the run or state is absent.
     *
     * @throws IllegalArgumentException if a run is active and castTo differs from the class registered for type
     */
    protected final <S extends BehaviorState> Optional<S> getContextState(@Nonnull BehaviorStateType type,
                                                                          @Nonnull Class<S> castTo) {
        if (this.context == null) {
            return Optional.empty();
        }
        return this.context.getState(type, castTo);
    }

    /**
     * Returns whether the behavior reported a committed effect since the previous call, and forgets the report.
     */
    public final boolean takeEffectCommittedReport() {
        return this.cadenceReports.takeEffectCommitted();
    }

    /**
     * Returns whether the behavior reported a failed attempt since the previous call, and forgets the report.
     */
    public final boolean takeFailedAttemptReport() {
        return this.cadenceReports.takeAttemptFailed();
    }

    /**
     * A read-only view of the current run's open obligations, newest first. Empty when no run is active.
     */
    public final Collection<TeardownObligation> openObligations() {
        if (this.context == null) {
            return List.of();
        }

        return this.context.getTeardownScope().openObligations();
    }

    @Override
    public Optional<BehaviorDeedLedger> getLastDeeds() {
        return Optional.ofNullable(this.lastDeeds);
    }

    @Override
    public BehaviorLifecycleResult getLastLifecycleResult() {
        return this.lastLifecycleResult;
    }

    protected boolean preTickGuard(int delta,
                                   @Nonnull Level world,
                                   @Nonnull T entity,
                                   @Nonnull BehaviorContext<T> context) {
        return true;
    }

    /**
     * Returns whether to turn toward the active target on each look update. Defaults to true. Return false for a
     * behavior that controls its own gaze, such as a trade, so automatic turns cannot override it.
     */
    protected boolean shouldLookAtActiveTarget() {
        return true;
    }

    private BehaviorContext<T> requireContext() {
        if (this.context == null) {
            throw new StopBehaviorException("Behavior context is null");
        }
        return this.context;
    }

    private void requireInitialized() {
        if (this.controlStep == null || this.expectedEndStage == null) {
            crashInvalidConfiguration("StateMachineBehavior for '%s' was not initialized. ".formatted(this.getClass().getSimpleName())
                    + "Call initializeStateMachine(...) as the final step of subclass constructor.");
        }
    }

    private static void crashInvalidConfiguration(@Nonnull String message) throws IllegalArgumentException {
        CrashUtil.crash(new BehaviorConfigurationCrashReport(new IllegalArgumentException(message)));
    }

    /**
     * Records the outcome of a terminal step. Only {@link StepResult.Fail} reports a failed attempt before the run
     * stops. A transition or an abort leaves that report unchanged.
     *
     * @throws StopBehaviorException if the result is a transition, a failure, or an abort
     */
    protected final void handleStepResult(@Nonnull StepResult result,
                                          @Nonnull StageKey endStage,
                                          @Nonnull String behaviorName) {
        if (result instanceof StepResult.NoOp || result instanceof StepResult.Complete) {
            return;
        }

        switch (result) {
            case StepResult.Transition(StageKey key) -> {
                if (key.equals(endStage)) {
                    this.lastLifecycleResult = BehaviorLifecycleResult.clean();
                    throw new StopBehaviorException("Behavior '%s' has ended".formatted(behaviorName));
                }

                this.getLog().error("Behavior '{}' produced unexpected transition '{}' (expected end '{}')",
                        behaviorName, key.name(), endStage.name());
                this.lastLifecycleResult = BehaviorLifecycleResult.fail("unexpected transition '%s'".formatted(key.name()));
                throw new StopBehaviorException("Behavior '%s' unexpected transition '%s'".formatted(behaviorName, key.name()));
            }
            case StepResult.Fail fail -> {
                this.requireContext().reportAttemptFailed();
                this.lastLifecycleResult = BehaviorLifecycleResult.fail(fail.code());
                // An expected failure needs only the stop reason, so a separate log entry would repeat it
                String reason = fail.details().isEmpty()
                        ? "Behavior '%s' failed with code '%s'".formatted(behaviorName, fail.code())
                        : "Behavior '%s' failed with code '%s' and details %s".formatted(behaviorName, fail.code(), fail.details());
                throw new StopBehaviorException(reason);
            }
            case StepResult.Abort abort -> {
                this.getLog().error("Behavior '{}' aborted with code {}", behaviorName, abort.code(), abort.cause());
                this.lastLifecycleResult = BehaviorLifecycleResult.abort(abort.code());
                throw new StopBehaviorException("Behavior '%s' aborted with code '%s'".formatted(behaviorName, abort.code()));
            }
            default -> {
            }
        }
    }

}
