package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.situational.FakeSituationalRule;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Random;
import java.util.Set;

/**
 * Installs runs of an action that never finishes into a {@link ForegroundActionExecutionState}, and reads which limit
 * the installed run has reached. It reaches the state's package-private members for tests in other packages.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InstalledRunFixtures {

    private static final BehaviorKey KEY = BehaviorKey.of("fixture_behavior");
    private static final BehaviorInvocation INVOCATION = new BehaviorInvocation(KEY, "", InvocationArguments.NONE);
    private static final ClockTicks RUN_CEILING = ClockTicks.of(1_000_000);
    private static final long RUN_ID_SEQUENCE_START = 1L;

    /**
     * Returns an execution state with no run installed.
     */
    public static ForegroundActionExecutionState newState() {
        return new ForegroundActionExecutionState(new BehaviorCadenceFacts(new Random(1)));
    }

    /**
     * Installs a planned run whose action is interruptible, started at the civil moment, with the civil cap, or none when
     * null.
     */
    public static void installPlannedRun(ForegroundActionExecutionState state,
                                         long startDayTime,
                                         @Nullable CivilDateTime civilCap) {
        ForegroundActionProposal proposal = new ForegroundActionProposal.Planned(INVOCATION,
                ExecutionOrigin.PLANNED_BLOCK_ACTION, new IgnoringOccurrence(), 1);
        install(state, proposal, new EndlessAction(true), startDayTime, civilCap);
    }

    /**
     * Installs a planned run whose action is not interruptible, started at the civil moment with no civil cap.
     */
    public static void installProtectedPlannedRun(ForegroundActionExecutionState state, long startDayTime) {
        ForegroundActionProposal proposal = new ForegroundActionProposal.Planned(INVOCATION,
                ExecutionOrigin.PLANNED_BLOCK_ACTION, new IgnoringOccurrence(), 1);
        install(state, proposal, new EndlessAction(false), startDayTime, null);
    }

    /**
     * Installs a situational run of the tier that started at the civil moment with no civil cap.
     */
    public static void installSituationalRun(ForegroundActionExecutionState state, SituationalTier tier, long startDayTime) {
        ForegroundActionProposal proposal = new ForegroundActionProposal.SituationalCatalog(
                new FakeSituationalRule(tier, true), INVOCATION, null);
        install(state, proposal, new EndlessAction(true), startDayTime, null);
    }

    public static void installSituationalRun(ForegroundActionExecutionState state,
                                             ForegroundActionProposal.SituationalCatalog proposal,
                                             long startDayTime) {
        install(state, proposal, new EndlessAction(true), startDayTime, null);
    }

    /**
     * Returns a run of an action that never finishes, started at the game time and at civil time zero, that is not
     * installed in any execution state. Its deadline is the ceiling counted from the start and the civil cap, or the
     * ceiling alone when the cap is null.
     */
    public static InstalledForegroundRun newRun(long runId, long startGameTime, ClockTicks runCeiling, @Nullable CivilDateTime civilCap) {
        ForegroundActionProposal proposal = new ForegroundActionProposal.Planned(INVOCATION,
                ExecutionOrigin.PLANNED_BLOCK_ACTION, new IgnoringOccurrence(), 1);
        return InstalledForegroundRun.builder()
                .id(new ForegroundRunId(runId))
                .proposal(proposal)
                .action(new EndlessAction(true))
                .runCeiling(runCeiling)
                .civilCap(civilCap)
                .startedAtGameTime(startGameTime)
                .startedAt(new CivilDateTime(0L))
                .build();
    }

    /**
     * Returns the reason the installed run ends at the civil moment, or null when it has not reached its civil cap or
     * its ceiling.
     */
    @Nullable
    public static ExecutionEndingReason endingReasonAt(ForegroundActionExecutionState state, long dayTime) {
        // Game time stays at the start, so only the civil cap can end the run
        ForegroundRunEnding ending = state.endRunAtReachedDeadline(0L, new CivilDateTime(dayTime));
        if (ending == null) {
            return null;
        }
        return ending.endingReason();
    }

    private static void install(ForegroundActionExecutionState state,
                                ForegroundActionProposal proposal,
                                ForegroundAction action,
                                long startDayTime,
                                @Nullable CivilDateTime civilCap) {
        ForegroundActionInstallResult result = state.tryInstall(new ForegroundRunId(RUN_ID_SEQUENCE_START), proposal,
                action, RUN_CEILING, civilCap, 0L, new CivilDateTime(startDayTime));
        if (!result.wasInstalled()) {
            throw new IllegalStateException("Fixture run was not installed: " + result.status());
        }
    }

    private static final class IgnoringOccurrence implements PlannedOccurrence {

        @Override
        public void reportAttemptStarted(long gameTime, CivilDateTime startedAt) {
        }

        @Override
        public void reportAttemptEnded(ExecutionOutcome outcome, long gameTime) {
        }

    }

    private static final class EndlessAction implements ForegroundAction {

        private final boolean interruptible;

        private EndlessAction(boolean interruptible) {
            this.interruptible = interruptible;
        }

        @Override
        public boolean checkPreconditions() {
            return true;
        }

        @Override
        public void start() {
        }

        @Override
        public void advanceOneTick() {
        }

        @Override
        public void stop() {
        }

        @Override
        public boolean hasFinished() {
            return false;
        }

        @Override
        public Set<BehaviorChannel> occupiedChannels() {
            return Set.of();
        }

        @Override
        public BehaviorDisplayMetadata displayInfo() {
            return BehaviorDisplayMetadata.builder()
                    .displayNameKey("fixture.display")
                    .iconItemId(ResourceLocation.withDefaultNamespace("stick"))
                    .build();
        }

        @Override
        public BehaviorCategory category() {
            return BehaviorCategory.WORK;
        }

        @Override
        public boolean isInterruptible() {
            return this.interruptible;
        }

        @Override
        public String diagnosticId() {
            return "fixture";
        }

    }

}
