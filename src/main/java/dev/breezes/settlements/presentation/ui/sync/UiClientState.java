package dev.breezes.settlements.presentation.ui.sync;

import dev.breezes.settlements.di.ClientScope;
import dev.breezes.settlements.di.ClientSessionResettable;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ServerBoundCloseUiPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ServerBoundHeartbeatUiPacket;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ClientMonotonicClock;
import jakarta.inject.Inject;
import lombok.Getter;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Client-side state for UI sessions and one pending open at a time. An open reply applies at most once and only to
 * the pending request it identifies.
 */
@ClientSide
@ClientScope
@NoArgsConstructor(onConstructor_ = @Inject)
public final class UiClientState implements ClientSessionResettable {

    // Liveness deadlines use elapsed time so they can expire while world ticks are stalled
    private static final long HEARTBEAT_INTERVAL_MILLIS = ClientMonotonicClock.millisIn(ClockTicks.seconds(2));
    private static final long HEARTBEAT_ACK_STALE_THRESHOLD_MILLIS = ClientMonotonicClock.millisIn(ClockTicks.seconds(6));

    private long activeSessionId = -1L;
    @Nullable
    private UiChannel activeChannel;
    private int activeVillagerEntityId = -1;
    @Getter
    @Nullable
    private String unavailableReasonKey;
    @Getter
    private boolean sessionTerminalUnavailable = false;

    /**
     * The positive ID of the pending open request, or zero while no open is pending.
     */
    private long pendingOpenRequestId = 0L;
    @Nullable
    private UiChannel pendingOpenChannel;
    private long pendingOpenStartedAtMillis = 0L;
    private long nextOpenRequestId = 1L;
    private long nextHeartbeatAtMillis = 0L;
    private long lastHeartbeatAckReceivedAtMillis = 0L;

    private void openSession(UiChannel channel, long sessionId, int villagerEntityId) {
        this.activeChannel = channel;
        this.activeSessionId = sessionId;
        this.activeVillagerEntityId = villagerEntityId;
        this.unavailableReasonKey = null;
        this.sessionTerminalUnavailable = false;
        long now = ClientMonotonicClock.nowMillis();
        this.nextHeartbeatAtMillis = now;
        this.lastHeartbeatAckReceivedAtMillis = now;
    }

    /**
     * Records a new pending open on the channel, replacing any earlier one, and clears the previous local session and
     * its unavailability.
     *
     * @return the new request's positive ID
     */
    public long beginPendingOpen(UiChannel channel) {
        this.resetSessionState();
        long requestId = this.nextOpenRequestId;
        // Wrap before overflow because request IDs must be positive on the wire
        this.nextOpenRequestId = requestId == Long.MAX_VALUE ? 1L : requestId + 1L;
        this.pendingOpenRequestId = requestId;
        this.pendingOpenChannel = channel;
        this.pendingOpenStartedAtMillis = ClientMonotonicClock.nowMillis();
        return requestId;
    }

    /**
     * Consumes the pending open and opens the session when the acknowledgment names it. Leaves all state unchanged
     * otherwise.
     *
     * @return whether the session was opened
     */
    public boolean applyOpenAcknowledgment(UiChannel channel, long requestId, long sessionId, int villagerEntityId) {
        if (!this.matchesPendingOpenRequest(channel, requestId)) {
            return false;
        }
        this.clearPendingOpenState();
        this.openSession(channel, sessionId, villagerEntityId);
        return true;
    }

    /**
     * Consumes the pending open and records the refusal reason as terminal unavailability when the refusal names it.
     * Leaves all state unchanged otherwise.
     *
     * @return whether the reason was recorded
     */
    public boolean applyOpenRefusal(UiChannel channel, long requestId, String reasonKey) {
        if (!this.matchesPendingOpenRequest(channel, requestId)) {
            return false;
        }
        this.clearPendingOpenState();
        this.recordTerminalUnavailability(reasonKey);
        return true;
    }

    /**
     * Clears the pending open only if its request ID matches the given ID.
     */
    public void clearPendingOpen(long requestId) {
        if (requestId == this.pendingOpenRequestId) {
            this.clearPendingOpenState();
        }
    }

    /**
     * Sends a close request if connected, then clears local session state if the session ID matches.
     */
    public void closeSession(UiChannel channel, long sessionId) {
        // A disconnecting client has no connection left to tell
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new ServerBoundCloseUiPacket(channel, sessionId));
        }
        this.clearSession(sessionId);
    }

    public void clearSession(long sessionId) {
        if (sessionId != this.activeSessionId) {
            return;
        }
        this.resetSessionState();
    }

    public boolean recordHeartbeatAck(long sessionId) {
        if (sessionId != this.activeSessionId) {
            return false;
        }
        this.lastHeartbeatAckReceivedAtMillis = ClientMonotonicClock.nowMillis();
        return true;
    }

    /**
     * Records terminal unavailability when the session ID is the active session's.
     *
     * @return whether the reason was recorded
     */
    public boolean markSessionUnavailable(long sessionId, String reasonKey) {
        if (sessionId <= 0 || sessionId != this.activeSessionId) {
            return false;
        }
        this.recordTerminalUnavailability(reasonKey);
        return true;
    }

    public void tickHeartbeatIfNeeded(long screenSessionId) {
        if (screenSessionId <= 0 || screenSessionId != this.activeSessionId || this.activeChannel == null) {
            return;
        }
        long now = ClientMonotonicClock.nowMillis();
        if (now < this.nextHeartbeatAtMillis) {
            return;
        }
        PacketDistributor.sendToServer(new ServerBoundHeartbeatUiPacket(this.activeChannel, screenSessionId));
        this.nextHeartbeatAtMillis = now + HEARTBEAT_INTERVAL_MILLIS;
    }

    public boolean isHeartbeatAckStale(long screenSessionId) {
        if (screenSessionId <= 0 || screenSessionId != this.activeSessionId) {
            return false;
        }
        return ClientMonotonicClock.nowMillis() - this.lastHeartbeatAckReceivedAtMillis > HEARTBEAT_ACK_STALE_THRESHOLD_MILLIS;
    }

    /**
     * Returns whether the open with the given request ID is still pending and older than the heartbeat acknowledgment
     * window.
     */
    public boolean isPendingOpenStale(long requestId) {
        if (requestId <= 0 || requestId != this.pendingOpenRequestId) {
            return false;
        }
        long unansweredMillis = ClientMonotonicClock.nowMillis() - this.pendingOpenStartedAtMillis;
        return unansweredMillis > HEARTBEAT_ACK_STALE_THRESHOLD_MILLIS;
    }

    public long activeSessionId() {
        return this.activeSessionId;
    }

    @Nullable
    public UiChannel activeChannel() {
        return this.activeChannel;
    }

    public int activeVillagerEntityId() {
        return this.activeVillagerEntityId;
    }

    public Optional<String> unavailableReasonKey() {
        return Optional.ofNullable(this.unavailableReasonKey);
    }

    @Override
    public void onClientSessionEnded() {
        // Discard pending requests and liveness deadlines so they cannot affect the next connection
        this.resetSessionState();
        this.clearPendingOpenState();
    }

    private boolean matchesPendingOpenRequest(UiChannel channel, long requestId) {
        return requestId > 0 && requestId == this.pendingOpenRequestId && channel == this.pendingOpenChannel;
    }

    private void clearPendingOpenState() {
        this.pendingOpenRequestId = 0L;
        this.pendingOpenChannel = null;
    }

    private void recordTerminalUnavailability(String reasonKey) {
        this.unavailableReasonKey = reasonKey;
        this.sessionTerminalUnavailable = true;
    }

    private void resetSessionState() {
        this.activeSessionId = -1L;
        this.activeChannel = null;
        this.activeVillagerEntityId = -1;
        this.unavailableReasonKey = null;
        this.sessionTerminalUnavailable = false;
        this.nextHeartbeatAtMillis = 0L;
        this.lastHeartbeatAckReceivedAtMillis = 0L;
    }

}
