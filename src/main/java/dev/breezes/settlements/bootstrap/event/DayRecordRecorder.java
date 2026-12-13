package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.infrastructure.minecraft.event.villager.VillagerActionEndedEvent;
import dev.breezes.settlements.infrastructure.minecraft.event.villager.VillagerPlanAdoptedEvent;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * Forwards each ended action and each plan adoption to the day record of the villager it concerns.
 */
@ServerSide
@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class DayRecordRecorder {

    @SubscribeEvent
    public void onVillagerActionEnded(VillagerActionEndedEvent event) {
        event.getVillager().getSettlementsBrain().dayRecord().recordEndedAction(event.getEndedAction());
    }

    @SubscribeEvent
    public void onVillagerPlanAdopted(VillagerPlanAdoptedEvent event) {
        event.getVillager().getSettlementsBrain().dayRecord().recordPlanAdoption(event.getAdoptedAt());
    }

}
