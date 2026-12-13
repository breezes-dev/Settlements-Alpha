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
     * Applies a snapshot only when its session ID matches both the active UI session and the open book. Requires the
     * client main thread.
     *
     * @param sessionId the positive session ID carried by the snapshot
     * @param snapshotName the snapshot name to log if the snapshot is discarded
     * @param bookStateApplicator the book state update for the snapshot
     */
    void apply(long sessionId,
               @Nonnull String snapshotName,
               @Nonnull Consumer<VillagerBookClientState> bookStateApplicator) {
        if (sessionId != this.uiClientState.activeSessionId()) {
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
