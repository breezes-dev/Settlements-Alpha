package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetState;
import lombok.Builder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * What a listed pet is like.
 *
 * @param customName the pet's custom name, or null when it has none
 * @param health     the pet's health
 * @param maxHealth  the pet's maximum health
 * @param position   where the pet is, or null when it is outside the reader's dimension
 * @param displayTag the tag the pet's own class made of its appearance, which must not be changed, or null when there
 *                   is none
 */
@Builder
public record VillagerListedPetState(@Nullable TranslatableName customName,
                                     float health,
                                     float maxHealth,
                                     @Nullable BlockPos position,
                                     @Nullable CompoundTag displayTag) {

    /**
     * The state as shown to a reader in the given dimension.
     */
    public static VillagerListedPetState seenFrom(@Nonnull PetState state,
                                                  @Nonnull ResourceKey<Level> readerDimension) {
        return VillagerListedPetState.builder()
                .customName(state.customName())
                .health(state.health())
                .maxHealth(state.maxHealth())
                // Coordinates in another dimension would read as a place in the reader's
                .position(state.dimension().equals(readerDimension) ? state.position() : null)
                .displayTag(state.displayTag())
                .build();
    }

    /**
     * The pet's health as a share of its maximum, from 0 to 1. It is 0 when the maximum is not positive.
     */
    public float healthShare() {
        if (this.maxHealth <= 0.0F) {
            return 0.0F;
        }

        return Math.clamp(this.health / this.maxHealth, 0.0F, 1.0F);
    }

}
