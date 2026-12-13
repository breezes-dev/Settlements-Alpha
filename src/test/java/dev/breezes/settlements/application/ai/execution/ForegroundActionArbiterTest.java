package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.situational.FakeSituationalRule;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForegroundActionArbiterTest {

    private static final BehaviorInvocation INVOCATION =
            new BehaviorInvocation(BehaviorKey.of("test_behavior"), "", InvocationArguments.NONE);

    @Test
    void isRunAdmittedDuring_plannedRunNeedsAnActivityThatAdmitsPlannedWork() {
        // Arrange
        InstalledForegroundRun run = installedPlannedRun();

        // Act and Assert
        assertTrue(ForegroundActionArbiter.isRunAdmittedDuring(run, null, false, true));
        assertFalse(ForegroundActionArbiter.isRunAdmittedDuring(run, null, false, false));
    }

    @Test
    void isRunAdmittedDuring_situationalRunIgnoresPlannedWorkAvailabilityAndAsksItsRule() {
        // Arrange
        InstalledForegroundRun admitted = installedSituationalRun(new FakeSituationalRule(SituationalTier.DUTY, true));
        InstalledForegroundRun refused = installedSituationalRun(new FakeSituationalRule(SituationalTier.DUTY, false));

        // Act and Assert
        assertTrue(ForegroundActionArbiter.isRunAdmittedDuring(admitted, null, true, false));
        assertFalse(ForegroundActionArbiter.isRunAdmittedDuring(refused, null, false, true));
    }

    @Test
    void isRunAdmittedDuring_situationalRunBelowDutyIsStoppedWhenTheActivityBecomesReactive() {
        // Arrange
        InstalledForegroundRun run = installedSituationalRun(new FakeSituationalRule(SituationalTier.REACTIVE, true));

        // Act and Assert
        assertFalse(ForegroundActionArbiter.isRunAdmittedDuring(run, null, true, false));
        assertTrue(ForegroundActionArbiter.isRunAdmittedDuring(run, null, false, false));
    }

    private static InstalledForegroundRun installedPlannedRun() {
        return installedRun(new ForegroundActionProposal.Planned(INVOCATION, ExecutionOrigin.PLANNED_BLOCK_ACTION,
                new PlannedOccurrence() {
                    @Override
                    public void reportAttemptStarted(long gameTime, CivilDateTime startedAt) {
                    }

                    @Override
                    public void reportAttemptEnded(ExecutionOutcome outcome, long gameTime) {
                    }
                }, 1));
    }

    private static InstalledForegroundRun installedSituationalRun(FakeSituationalRule rule) {
        return installedRun(new ForegroundActionProposal.SituationalCatalog(rule, INVOCATION, null));
    }

    private static InstalledForegroundRun installedRun(ForegroundActionProposal proposal) {
        return InstalledForegroundRun.builder()
                .id(new ForegroundRunId(1))
                .proposal(proposal)
                .action(new IdleAction())
                .runCeiling(ClockTicks.of(600))
                .startedAtGameTime(0L)
                .startedAt(new CivilDateTime(0L))
                .build();
    }

    private static final class IdleAction implements ForegroundAction {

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
                    .displayNameKey("test.display")
                    .iconItemId(ResourceLocation.withDefaultNamespace("stick"))
                    .build();
        }

        @Override
        public BehaviorCategory category() {
            return BehaviorCategory.WORK;
        }

        @Override
        public boolean isInterruptible() {
            return true;
        }

        @Override
        public String diagnosticId() {
            return "idle";
        }

    }

}
