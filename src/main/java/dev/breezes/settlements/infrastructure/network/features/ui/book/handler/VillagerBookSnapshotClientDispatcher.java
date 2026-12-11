package dev.breezes.settlements.infrastructure.network.features.ui.book.handler;

import dev.breezes.settlements.presentation.ui.book.VillagerBookClientState;
import dev.breezes.settlements.presentation.ui.book.VillagerBookScreen;
import dev.breezes.settlements.presentation.ui.sync.UiClientState;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.CustomLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

@CustomLog
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
final class VillagerBookSnapshotClientDispatcher {

    private final UiClientState uiClientState;
    private final VillagerBookClientState bookState;

    /**
     * Applies a snapshot only when its session ID matches both the active UI session and the open book. Records receipt
     * for a matching UI session even when there is no matching book. Requires the client main thread.
     *
     * @param snapshotName the snapshot's name for the log
     */
    void apply(long sessionId,
               @Nonnull String snapshotName,
               @Nonnull Consumer<VillagerBookClientState> bookStateApplicator) {
        if (!this.uiClientState.recordSnapshotReceived(sessionId)) {
            log.debug("Ignoring stale {} sessionId={}", snapshotName, sessionId);
            return;
        }

        Screen activeScreen = Minecraft.getInstance().screen;
        if (!(activeScreen instanceof VillagerBookScreen bookScreen) || bookScreen.getSessionId() != sessionId) {
            log.debug("Ignoring {} sessionId={} because the open book does not hold that session",
                    snapshotName, sessionId);
            return;
        }

        bookStateApplicator.accept(this.bookState);
    }

}
