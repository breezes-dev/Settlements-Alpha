package dev.breezes.settlements.infrastructure.minecraft.event.villager;

import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import lombok.Getter;
import net.neoforged.bus.api.Event;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A villager's tick adopted a planning bundle in place of the one it held. Posted on the NeoForge bus on the server
 * thread, at most once per villager tick, after adoption has completed. A tick that adopts more than once posts one
 * event carrying the bundle in force after the tick. Not cancellable.
 */
@Getter
public final class VillagerPlanAdoptedEvent extends Event {

    private final BaseVillager villager;

    /**
     * The bundle the villager holds after the tick.
     */
    private final PlanningBundle adoptedBundle;

    /**
     * The bundle the villager held before the tick; null on its first tick and after a brain refresh reset its
     * planning state.
     */
    @Nullable
    private final PlanningBundle replacedBundle;

    /**
     * The villager's civil time when it adopted the bundle, which falls on the bundle's calendar day.
     */
    private final CivilDateTime adoptedAt;

    public VillagerPlanAdoptedEvent(@Nonnull BaseVillager villager,
                                    @Nonnull PlanningBundle adoptedBundle,
                                    @Nullable PlanningBundle replacedBundle,
                                    @Nonnull CivilDateTime adoptedAt) {
        this.villager = villager;
        this.adoptedBundle = adoptedBundle;
        this.replacedBundle = replacedBundle;
        this.adoptedAt = adoptedAt;
    }

}
