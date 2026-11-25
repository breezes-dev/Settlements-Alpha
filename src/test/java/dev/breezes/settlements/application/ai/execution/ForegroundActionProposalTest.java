package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.application.ai.situational.FakeSituationalRule;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ForegroundActionProposalTest {

    private static final BehaviorInvocation INVOCATION =
            new BehaviorInvocation(BehaviorKey.of("test_behavior"), "", InvocationArguments.NONE);
    private static final PlannedOccurrence OCCURRENCE = new PlannedOccurrence() {
        @Override
        public void reportAttemptStarted(long gameTime) {
        }

        @Override
        public void reportAttemptEnded(ExecutionOutcome outcome, long gameTime) {
        }
    };

    @Test
    void planned_whenOriginIsSituational_isRejected() {
        // Act and Assert
        assertThrows(IllegalArgumentException.class,
                () -> new ForegroundActionProposal.Planned(INVOCATION, ExecutionOrigin.SITUATIONAL, OCCURRENCE));
    }

    @Test
    void planned_whenOriginIsGapFilling_isAccepted() {
        // Act and Assert
        assertDoesNotThrow(
                () -> new ForegroundActionProposal.Planned(INVOCATION, ExecutionOrigin.PLANNED_GAP_FILLING, OCCURRENCE));
    }

    @Test
    void situationalCatalog_takesItsTierFromTheAdmittingRule() {
        // Arrange
        FakeSituationalRule rule = new FakeSituationalRule(SituationalTier.DUTY);

        // Act
        ForegroundActionProposal.SituationalCatalog proposal = new ForegroundActionProposal.SituationalCatalog(
                rule, INVOCATION, null);

        // Assert
        assertEquals(SituationalTier.DUTY, proposal.situationalTier());
        assertEquals(ExecutionOrigin.SITUATIONAL, proposal.origin());
    }

}
