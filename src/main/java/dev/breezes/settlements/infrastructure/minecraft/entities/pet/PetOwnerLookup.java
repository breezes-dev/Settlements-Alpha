package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.mixins.LevelMixin;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PetOwnerLookup {

    /**
     * Finds the loaded villager that owns the pet.
     *
     * @return the villager with the pet's owner UUID, or null if the pet has no owner UUID or that entity is not
     * loaded or is not a {@link BaseVillager}
     */
    @Nullable
    public static BaseVillager findLoadedVillagerOwner(@Nonnull TamableAnimal pet) {
        if (pet.getOwnerUUID() == null) {
            return null;
        }

        Level level = pet.level();
        if (!(level instanceof LevelMixin levelAccessor)) {
            return null;
        }

        Entity owner = levelAccessor.invokeGetEntities().get(pet.getOwnerUUID());
        if (!(owner instanceof BaseVillager villager)) {
            return null;
        }

        return villager;
    }

}
