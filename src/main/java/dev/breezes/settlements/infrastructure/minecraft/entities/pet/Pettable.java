package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import dev.breezes.settlements.domain.tags.SettlementsEntityTypeTags;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Hook for an animal that reacts to petting in its own way. Implementing it does not make an animal eligible to be
 * petted: eligibility comes from the {@link SettlementsEntityTypeTags#PETTABLE} tag.
 */
public interface Pettable {

    /**
     * Triggers this animal's pet reaction from the given actor.
     *
     * @return whether the pet landed (false while on cooldown, when the animal turned it down, or when called
     * client-side)
     */
    boolean pet(@Nonnull LivingEntity actor);

    /**
     * Returns whether this animal has had enough of being petted and turns down further pets for now.
     * Meaningful only on the server.
     */
    default boolean isAnnoyedByPetting() {
        return false;
    }

}
