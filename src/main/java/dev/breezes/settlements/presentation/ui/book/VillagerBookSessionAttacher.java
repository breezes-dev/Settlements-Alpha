package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.sync.UiScreenOpener;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.presentation.ui.sync.UiClientState;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.client.Minecraft;

/**
 * Session attachment for a villager book that is already open when the server responds.
 */
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerBookSessionAttacher implements UiScreenOpener {

    private final UiClientState uiClientState;

    /**
     * Opens no screen. Attaches the session to the open book for the given villager, or requests closure if no
     * matching book is open.
     */
    @Override
    public void openScreen(long sessionId, int villagerEntityId) {
        if (Minecraft.getInstance().screen instanceof VillagerBookScreen bookScreen
                && bookScreen.getVillagerEntityId() == villagerEntityId) {
            bookScreen.attachSession(sessionId);
            return;
        }
        // An unattached session would otherwise stay open until it times out
        this.uiClientState.closeSession(UiChannel.VILLAGER_BOOK, sessionId);
    }

}
