package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EndedActionTest {

    private static final BehaviorKey KEY = BehaviorKey.of("test_behavior");
    private static final CivilDateTime STARTED_AT = new CivilDateTime(30_000L);
    private static final CivilDateTime ENDED_AT = new CivilDateTime(31_000L);
    private static final String SUPPLEMENTARY_CHARACTER = "😀";
    private static final ActionRecipient RECIPIENT = ActionRecipient.builder().entityTypeId("minecraft:villager").build();

    @ParameterizedTest
    @EnumSource(value = ExecutionOrigin.class, names = {"PLANNED_BLOCK_ACTION", "PLANNED_GAP_FILLING"})
    void acceptsAPositiveSerial_whenTheOriginIsPlanned(ExecutionOrigin origin) {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(origin)).installationSerial(2);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutionOrigin.class, names = {"PLANNED_BLOCK_ACTION", "PLANNED_GAP_FILLING"})
    void rejectsNoSerial_whenTheOriginIsPlanned(ExecutionOrigin origin) {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(origin))
                .installationSerial(EndedAction.NO_INSTALLATION_SERIAL);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsASerial_whenTheOriginIsSituational() {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(ExecutionOrigin.SITUATIONAL))
                .installationSerial(2);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void acceptsNoSerial_whenTheOriginIsSituational() {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(ExecutionOrigin.SITUATIONAL))
                .installationSerial(EndedAction.NO_INSTALLATION_SERIAL);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void acceptsARecipient_whenTheActionStarted() {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(ExecutionOrigin.SITUATIONAL))
                .recipient(RECIPIENT);

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void rejectsARecipient_whenTheActionNeverStarted() {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(neverStarted(ExecutionOrigin.SITUATIONAL))
                .recipient(RECIPIENT);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsAMissingReason() {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(ExecutionOrigin.SITUATIONAL)).reason(null);

        // Act, Assert
        assertThrows(NullPointerException.class, builder::build);
    }

    @Test
    void acceptsAReasonAtTheInvocationLimit() {
        // Arrange
        // each supplementary character is two chars but one code point
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(ExecutionOrigin.SITUATIONAL))
                .reason(SUPPLEMENTARY_CHARACTER.repeat(AgendaInvocation.MAX_REASON_CODE_POINTS));

        // Act, Assert
        assertDoesNotThrow(builder::build);
    }

    @Test
    void rejectsAReasonPastTheInvocationLimit() {
        // Arrange
        EndedAction.EndedActionBuilder builder = endedActionBuilder(started(ExecutionOrigin.SITUATIONAL))
                .reason(SUPPLEMENTARY_CHARACTER.repeat(AgendaInvocation.MAX_REASON_CODE_POINTS + 1));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    private static EndedAction.EndedActionBuilder endedActionBuilder(ExecutionOutcome outcome) {
        return EndedAction.builder()
                .outcome(outcome)
                .reason("")
                .installationSerial(outcome.origin() == ExecutionOrigin.SITUATIONAL ? EndedAction.NO_INSTALLATION_SERIAL : 1);
    }

    private static ExecutionOutcome started(ExecutionOrigin origin) {
        return outcomeBuilder(origin)
                .startedAt(STARTED_AT)
                .endingReason(ExecutionEndingReason.COMPLETED)
                .build();
    }

    private static ExecutionOutcome neverStarted(ExecutionOrigin origin) {
        return outcomeBuilder(origin)
                .startedAt(null)
                .endingReason(ExecutionEndingReason.PRECONDITIONS_FAILED)
                .build();
    }

    private static ExecutionOutcome.ExecutionOutcomeBuilder outcomeBuilder(ExecutionOrigin origin) {
        return ExecutionOutcome.builder()
                .behaviorKey(KEY)
                .origin(origin)
                .situationalTier(origin == ExecutionOrigin.SITUATIONAL ? SituationalTier.DUTY : null)
                .endedAt(ENDED_AT);
    }

}
