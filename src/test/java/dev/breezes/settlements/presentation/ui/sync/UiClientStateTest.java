package dev.breezes.settlements.presentation.ui.sync;

import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiClientStateTest {

    private static final int VILLAGER_ENTITY_ID = 7;
    private static final long SESSION_ID = 40L;
    private static final String REASON_KEY = "reason.test";

    @Test
    void issuesDistinctPositiveRequestIds() {
        // Arrange
        UiClientState state = new UiClientState();

        // Act
        long first = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);
        long second = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Assert
        assertTrue(first > 0);
        assertTrue(second > 0);
        assertNotEquals(first, second);
    }

    @Test
    void appliesAcknowledgmentOnce_whenItNamesThePendingOpen() {
        // Arrange
        UiClientState state = new UiClientState();
        long requestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Act
        boolean first = state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, requestId, SESSION_ID, VILLAGER_ENTITY_ID);
        boolean second = state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, requestId, SESSION_ID + 1, VILLAGER_ENTITY_ID);

        // Assert
        assertTrue(first);
        assertFalse(second);
        assertEquals(SESSION_ID, state.activeSessionId());
        assertEquals(VILLAGER_ENTITY_ID, state.activeVillagerEntityId());
    }

    @Test
    void rejectsAcknowledgment_whenItNamesAnEarlierRequest() {
        // Arrange
        UiClientState state = new UiClientState();
        long earlierRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);
        long newerRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Act
        boolean applied = state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, earlierRequestId, SESSION_ID, VILLAGER_ENTITY_ID);

        // Assert
        assertFalse(applied);
        assertEquals(-1L, state.activeSessionId());
        assertTrue(state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, newerRequestId, SESSION_ID, VILLAGER_ENTITY_ID));
    }

    @Test
    void keepsActiveSession_whenAcknowledgmentNamesNoPendingOpen() {
        // Arrange
        UiClientState state = new UiClientState();
        long activeRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);
        state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, activeRequestId, SESSION_ID, VILLAGER_ENTITY_ID);

        // Act
        boolean applied = state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, activeRequestId + 100, SESSION_ID + 1, VILLAGER_ENTITY_ID);

        // Assert
        assertFalse(applied);
        assertEquals(SESSION_ID, state.activeSessionId());
    }

    @Test
    void keepsNewerPendingOpen_whenClearedWithAnEarlierRequestId() {
        // Arrange
        UiClientState state = new UiClientState();
        long earlierRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);
        long newerRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Act
        state.clearPendingOpen(earlierRequestId);

        // Assert
        assertTrue(state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, newerRequestId, SESSION_ID, VILLAGER_ENTITY_ID));
    }

    @Test
    void dropsPendingOpen_whenClearedWithItsOwnRequestId() {
        // Arrange
        UiClientState state = new UiClientState();
        long requestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Act
        state.clearPendingOpen(requestId);

        // Assert
        assertFalse(state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, requestId, SESSION_ID, VILLAGER_ENTITY_ID));
    }

    @Test
    void recordsRefusalReasonOnce_whenItNamesThePendingOpen() {
        // Arrange
        UiClientState state = new UiClientState();
        long requestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Act
        boolean first = state.applyOpenRefusal(UiChannel.VILLAGER_BOOK, requestId, REASON_KEY);
        boolean second = state.applyOpenRefusal(UiChannel.VILLAGER_BOOK, requestId, "reason.other");

        // Assert
        assertTrue(first);
        assertFalse(second);
        assertTrue(state.isSessionTerminalUnavailable());
        assertEquals(REASON_KEY, state.getUnavailableReasonKey());
    }

    @Test
    void dropsRefusal_whenItNamesAnEarlierRequest() {
        // Arrange
        UiClientState state = new UiClientState();
        long earlierRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);
        long newerRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Act
        boolean applied = state.applyOpenRefusal(UiChannel.VILLAGER_BOOK, earlierRequestId, REASON_KEY);

        // Assert
        assertFalse(applied);
        assertFalse(state.isSessionTerminalUnavailable());
        assertTrue(state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, newerRequestId, SESSION_ID, VILLAGER_ENTITY_ID));
    }

    @Test
    void clearsRefusalReason_whenANewOpenBegins() {
        // Arrange
        UiClientState state = new UiClientState();
        long refusedRequestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);
        state.applyOpenRefusal(UiChannel.VILLAGER_BOOK, refusedRequestId, REASON_KEY);

        // Act
        state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Assert
        assertFalse(state.isSessionTerminalUnavailable());
        assertTrue(state.unavailableReasonKey().isEmpty());
    }

    @Test
    void marksNothingUnavailable_whenNoSessionIsActive() {
        // Arrange
        UiClientState state = new UiClientState();

        // Act
        boolean applied = state.markSessionUnavailable(state.activeSessionId(), REASON_KEY);

        // Assert
        assertFalse(applied);
        assertFalse(state.isSessionTerminalUnavailable());
    }

    @Test
    void marksSessionUnavailable_onlyForTheActiveSessionId() {
        // Arrange
        UiClientState state = new UiClientState();
        long requestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);
        state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, requestId, SESSION_ID, VILLAGER_ENTITY_ID);

        // Act
        boolean otherSession = state.markSessionUnavailable(SESSION_ID + 1, REASON_KEY);
        boolean unavailableAfterOtherSession = state.isSessionTerminalUnavailable();
        boolean activeSession = state.markSessionUnavailable(SESSION_ID, REASON_KEY);

        // Assert
        assertFalse(otherSession);
        assertFalse(unavailableAfterOtherSession);
        assertTrue(activeSession);
        assertTrue(state.isSessionTerminalUnavailable());
        assertEquals(REASON_KEY, state.getUnavailableReasonKey());
    }

    @Test
    void forgetsPendingOpen_whenClientSessionEnds() {
        // Arrange
        UiClientState state = new UiClientState();
        long requestId = state.beginPendingOpen(UiChannel.VILLAGER_BOOK);

        // Act
        state.onClientSessionEnded();

        // Assert
        assertFalse(state.applyOpenAcknowledgment(UiChannel.VILLAGER_BOOK, requestId, SESSION_ID, VILLAGER_ENTITY_ID));
    }

}
