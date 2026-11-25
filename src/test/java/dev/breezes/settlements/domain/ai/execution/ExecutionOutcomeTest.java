package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExecutionOutcomeTest {

    private static final CivilDateTime STARTED_AT = new CivilDateTime(30_000L);
    private static final CivilDateTime ENDED_AT = new CivilDateTime(31_000L);

    @Test
    void rejectsAStart_whenTheReasonMeansTheActionNeverStarted() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.PRECONDITIONS_FAILED)
                .startedAt(STARTED_AT);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsAMissingStart_whenTheReasonMeansTheActionStarted() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.COMPLETED)
                .startedAt(null);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void acceptsAMissingStart_whenTheActionNeverStarted() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.EXCEPTION_BEFORE_START)
                .startedAt(null);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void acceptsAnExpiryCause_whenTheStartWindowExpired() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                .startedAt(null)
                .startWindowExpiryCause(StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void rejectsAMissingExpiryCause_whenTheStartWindowExpired() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                .startedAt(null)
                .startWindowExpiryCause(null);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsAnExpiryCause_whenTheStartWindowDidNotExpire() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.PRECONDITIONS_FAILED)
                .startedAt(null)
                .startWindowExpiryCause(StartWindowExpiryCause.EARLIER_PLANNED_WORK);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsAnExpiredStartWindow_whenTheOriginIsSituational() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .origin(ExecutionOrigin.SITUATIONAL)
                .situationalTier(SituationalTier.OPPORTUNISTIC)
                .endingReason(ExecutionEndingReason.START_WINDOW_EXPIRED)
                .startedAt(null)
                .startWindowExpiryCause(StartWindowExpiryCause.ANOTHER_ADMITTED_ACTION);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void acceptsAnEndBeforeTheStart_afterAClockRewind() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.CLOCK_JUMP_DETECTED)
                .startedAt(ENDED_AT)
                .endedAt(STARTED_AT);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void rejectsADisplacingBehavior_whenTheActionWasNotDisplaced() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.ACTIVITY_NO_LONGER_ADMITS)
                .displacingBehaviorKey(BehaviorKey.THROW_POTIONS);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void acceptsADisplacement_withOrWithoutADisplacingCatalogBehavior() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .endingReason(ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION);

        // Act, Assert
        assertDoesNotThrow(() -> builder.displacingBehaviorKey(BehaviorKey.THROW_POTIONS).build());
        assertDoesNotThrow(() -> builder.displacingBehaviorKey(null).build());
    }

    @Test
    void rejectsASituationalOriginWithoutATier() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .origin(ExecutionOrigin.SITUATIONAL)
                .situationalTier(null);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void acceptsASituationalOriginWithItsTier() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .origin(ExecutionOrigin.SITUATIONAL)
                .situationalTier(SituationalTier.DUTY);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void rejectsAPlannedOriginWithATier() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder = outcomeBuilder()
                .origin(ExecutionOrigin.PLANNED_GAP_FILLING)
                .situationalTier(SituationalTier.OPPORTUNISTIC);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsTheReservedAmbientKey() {
        // Arrange
        ExecutionOutcome.ExecutionOutcomeBuilder builder =
                outcomeBuilder().behaviorKey(new BehaviorKey(AmbientInvocation.ID));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    private static ExecutionOutcome.ExecutionOutcomeBuilder outcomeBuilder() {
        return ExecutionOutcome.builder()
                .behaviorKey(BehaviorKey.FISHING)
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .startedAt(STARTED_AT)
                .endedAt(ENDED_AT)
                .endingReason(ExecutionEndingReason.COMPLETED);
    }

}
