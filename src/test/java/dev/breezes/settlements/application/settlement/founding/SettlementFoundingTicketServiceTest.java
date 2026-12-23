package dev.breezes.settlements.application.settlement.founding;

import dev.breezes.settlements.application.settlement.founding.SettlementFoundingOutcome.Reason;
import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingTally.FoundingRefusalAction;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Map;

import static java.util.Map.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SettlementFoundingTicketServiceTest {

    private static final Map<Reason, FoundingRefusalAction> EXPECTED_ACTIONS = Map.ofEntries(
            // Unlikely to change soon, so the bell says why and is left alone for a while
            entry(Reason.TOO_FEW_CHUNKS, FoundingRefusalAction.RETRY_LATER_SHORT_OF_LAND),
            entry(Reason.UNNAMED, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE),
            entry(Reason.NOT_STORED, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE),
            // Passes once chunks load or villagers settle in
            entry(Reason.BELL_UNLOADED, FoundingRefusalAction.WAIT_AGAIN),
            entry(Reason.AREA_NOT_READY, FoundingRefusalAction.WAIT_AGAIN),
            entry(Reason.TOO_FEW_FOUNDERS, FoundingRefusalAction.WAIT_AGAIN),
            // The founding already under way decides
            entry(Reason.IN_FLIGHT, FoundingRefusalAction.STAY_DUE),
            // No founding can follow at this bell
            entry(Reason.DIMENSION_EXCLUDED, FoundingRefusalAction.DROP),
            entry(Reason.NO_BELL, FoundingRefusalAction.DROP),
            entry(Reason.CLAIMED, FoundingRefusalAction.DROP));

    @ParameterizedTest
    @EnumSource(Reason.class)
    void refusal_leavesTheBellAsItsReasonCallsFor(Reason reason) {
        // Act
        FoundingRefusalAction action = SettlementFoundingTicketService.refusalActionFor(reason);

        // Assert
        assertEquals(EXPECTED_ACTIONS.get(reason), action);
    }

}
