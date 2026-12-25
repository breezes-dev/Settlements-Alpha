package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.OwnableEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A pet that can belong to a villager. It checks the authoritative server-wide record on entry to a server level,
 * forgets an owner if the bond is missing, saves its state with the bond on entering and leaving a server level, and
 * drops its bond on death or permanent removal.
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

    /**
     * A new tag of what makes this pet look different from another of its kind. Its health is not part of it. The keys
     * are the implementing class's own.
     */
    CompoundTag snapshotDisplayTag();

    /**
     * The display tag this pet would have once loaded from a save made now, with the same keys as
     * {@link #snapshotDisplayTag}. It is the current one unless the class overrides it.
     */
    default CompoundTag snapshotDisplayTagAfterReload() {
        return this.snapshotDisplayTag();
    }

    /**
     * Makes this newly made pet look like the one of its class the display tag was taken from. Whatever the tag leaves
     * out, or names that doesn't exist, stays as it is on a new pet. Use only on a client-only pet that is in no level.
     */
    void loadDisplayTag(@Nonnull CompoundTag displayTag);

    /**
     * The sound this pet makes when petted.
     */
    SoundEvent getPettingSound();

    /**
     * The sound this pet makes when it turns something down, such as a name.
     */
    SoundEvent getAnnoyedSound();

}
