package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.world.entity.OwnableEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A pet that can belong to a villager. It checks the authoritative server-wide record on entry to a server level,
 * forgets an owner if the bond is missing, and drops its bond on death or permanent removal.
 */
public interface VillagerPet extends OwnableEntity {

    /**
     * The owning villager loaded in this pet's level, or null if no such villager is present.
     */
    @Nullable
    @Override
    BaseVillager getOwner();

    /**
     * Sets the owner UUID, tames the pet, and records the bond, replacing any previous owner. Server only.
     */
    void bindToVillagerOwner(@Nonnull BaseVillager owner);

    /**
     * Clears this pet's owner and returns it to the state of a pet no villager owns. Leaves the record unchanged.
     */
    void forgetVillagerOwner();

}
