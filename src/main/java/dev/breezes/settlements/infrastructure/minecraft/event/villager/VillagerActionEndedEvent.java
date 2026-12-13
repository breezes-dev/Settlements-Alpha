package dev.breezes.settlements.infrastructure.minecraft.event.villager;

import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.Getter;
import net.neoforged.bus.api.Event;

import javax.annotation.Nonnull;

/**
 * A villager's intended catalog action has ended. Posted on the NeoForge bus once per ended intended action,
 * including one that never started, after its run has stopped and the villager no longer holds it. Not cancellable.
 */
@Getter
public final class VillagerActionEndedEvent extends Event {

    private final BaseVillager villager;
    private final EndedAction endedAction;

    public VillagerActionEndedEvent(@Nonnull BaseVillager villager, @Nonnull EndedAction endedAction) {
        this.villager = villager;
        this.endedAction = endedAction;
    }

}
