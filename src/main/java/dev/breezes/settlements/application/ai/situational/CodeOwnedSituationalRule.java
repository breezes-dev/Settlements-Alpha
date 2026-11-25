package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A situational rule considered independently of the villager's adopted intentions.
 */
public interface CodeOwnedSituationalRule extends SituationalRule {

    /**
     * Returns the warranted action, or null when the trigger finds no opportunity.
     */
    @Nullable
    SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager);

}
