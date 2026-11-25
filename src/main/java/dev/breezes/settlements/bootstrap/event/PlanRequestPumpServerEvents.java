package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.application.ai.planning.PlanRequestService;
import dev.breezes.settlements.di.ServerScope;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Runs the PLAN request service's due assemblies and batches every server tick.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class PlanRequestPumpServerEvents {

    private final PlanRequestService planRequestService;

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        // Use wall clock, not game time. This should not be influenced by server TPS
        this.planRequestService.pump(System.nanoTime());
    }

}
