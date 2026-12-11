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
 * Client-side state for the active UI sync session and the latest tracked open request. Liveness checks use elapsed
 * time so their deadlines can expire even when a stalled server stops the world clock.
 */
@ClientSide
@ClientScope
@NoArgsConstructor(onConstructor_ = @Inject)
public final class UiClientState implements ClientSessionResettable {

    private static final long HEARTBEAT_INTERVAL_MILLIS = ClientMonotonicClock.millisIn(ClockTicks.seconds(2));
    private static final long SNAPSHOT_STALE_THRESHOLD_MILLIS = ClientMonotonicClock.millisIn(ClockTicks.seconds(4));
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
     * The channel of the latest tracked open request. Tracking survives session changes on the same channel. Null
     * before a request is tracked, after disconnect, or when a different channel opens a session.
     */
    @Nullable
    private UiChannel pendingOpenChannel;
    private long pendingOpenStartedAtMillis = 0L;
    private long nextHeartbeatAtMillis = 0L;
    private long lastSnapshotReceivedAtMillis = 0L;
    private long lastHeartbeatAckReceivedAtMillis = 0L;
    private int snapshotReceiveCount = 0;

    public void openSession(UiChannel channel, long sessionId, int villagerEntityId) {
        // Discard the old request so a delayed refusal cannot mark the new channel's session unavailable
        if (channel != this.pendingOpenChannel) {
            this.pendingOpenChannel = null;
        }
        this.activeChannel = channel;
        this.activeSessionId = sessionId;
        this.activeVillagerEntityId = villagerEntityId;
        this.unavailableReasonKey = null;
        this.sessionTerminalUnavailable = false;
        long now = ClientMonotonicClock.nowMillis();
        this.nextHeartbeatAtMillis = now;
        this.lastSnapshotReceivedAtMillis = now;
        this.lastHeartbeatAckReceivedAtMillis = now;
        this.snapshotReceiveCount = 0;
    }

    /**
     * Starts tracking an open request on the channel and clears the previous local session and its unavailability.
     */
    public void beginPendingOpen(UiChannel channel) {
        this.resetSessionState();
        this.pendingOpenChannel = channel;
        this.pendingOpenStartedAtMillis = ClientMonotonicClock.nowMillis();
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

    public boolean recordSnapshotReceived(long sessionId) {
        if (sessionId != this.activeSessionId) {
            return false;
        }
        this.lastSnapshotReceivedAtMillis = ClientMonotonicClock.nowMillis();
        this.snapshotReceiveCount++;
        return true;
    }

    public boolean recordHeartbeatAck(long sessionId) {
        if (sessionId != this.activeSessionId) {
            return false;
        }
        this.lastHeartbeatAckReceivedAtMillis = ClientMonotonicClock.nowMillis();
        return true;
    }

    /**
     * Records terminal unavailability for a matching session or open request. A positive session ID must match the
     * active session. A nonpositive ID identifies an open refusal, which must match the active or tracked channel
     * because it has no session ID to match.
     *
     * @return true if the reason was recorded
     */
    public boolean markUnavailable(UiChannel channel, long sessionId, String reasonKey) {
        boolean matchesSessionOrOpenRequest = sessionId > 0
                ? sessionId == this.activeSessionId
                : channel == this.activeChannel || channel == this.pendingOpenChannel;
        if (!matchesSessionOrOpenRequest) {
            return false;
        }
        this.unavailableReasonKey = reasonKey;
        this.sessionTerminalUnavailable = true;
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

    public boolean isSnapshotUpdateStale(long screenSessionId) {
        if (screenSessionId <= 0 || screenSessionId != this.activeSessionId || this.snapshotReceiveCount == 0) {
            return false;
        }
        return ClientMonotonicClock.nowMillis() - this.lastSnapshotReceivedAtMillis > SNAPSHOT_STALE_THRESHOLD_MILLIS;
    }

    public boolean isHeartbeatAckStale(long screenSessionId) {
        if (screenSessionId <= 0 || screenSessionId != this.activeSessionId) {
            return false;
        }
        return ClientMonotonicClock.nowMillis() - this.lastHeartbeatAckReceivedAtMillis > HEARTBEAT_ACK_STALE_THRESHOLD_MILLIS;
    }

    /**
     * Returns whether the given channel's tracked open request is older than the heartbeat acknowledgment window.
     */
    public boolean isPendingOpenStale(UiChannel channel) {
        if (channel != this.pendingOpenChannel) {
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
        // Unconditional, unlike clearSession: there is no surviving session whose id could still match, and a
        // session left open here would have the next connection's first screen adopt its liveness timers.
        this.resetSessionState();
        this.pendingOpenChannel = null;
    }

    private void resetSessionState() {
        this.activeSessionId = -1L;
        this.activeChannel = null;
        this.activeVillagerEntityId = -1;
        this.unavailableReasonKey = null;
        this.sessionTerminalUnavailable = false;
        this.nextHeartbeatAtMillis = 0L;
        this.lastSnapshotReceivedAtMillis = 0L;
        this.lastHeartbeatAckReceivedAtMillis = 0L;
        this.snapshotReceiveCount = 0;
    }

}
