package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.application.settlement.founding.SettlementFoundingStatusSync;
import dev.breezes.settlements.application.settlement.founding.SettlementFoundingTicketService;
import dev.breezes.settlements.di.ServerScope;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Server event handlers for founding tickets and bell status. Each level's reports last only until it unloads.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class SettlementFoundingTicketServerEvents {

    private final SettlementFoundingTicketService foundingTicketService;
    private final SettlementFoundingStatusSync foundingStatusSync;

    @SubscribeEvent
    public void onLevelTickPost(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            this.foundingTicketService.tick(level);
        }
    }

    // A chunk can miss updates below full status and return without a load event, so refresh it before sending
    @SubscribeEvent
    public void onChunkWatch(ChunkWatchEvent.Watch event) {
        this.foundingStatusSync.reconcile(event.getLevel(), event.getChunk());
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            this.foundingTicketService.forgetLevel(level);
        }
    }

}
