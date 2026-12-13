package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.infrastructure.minecraft.event.villager.VillagerActionEndedEvent;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * Appends each ended action's outcome to the feedback log of the villager that performed it.
 */
@ServerSide
@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class ExecutionFeedbackRecorder {

    @SubscribeEvent
    public void onVillagerActionEnded(VillagerActionEndedEvent event) {
        event.getVillager().getSettlementsBrain().executionFeedback().append(event.getEndedAction().outcome());
    }

}
