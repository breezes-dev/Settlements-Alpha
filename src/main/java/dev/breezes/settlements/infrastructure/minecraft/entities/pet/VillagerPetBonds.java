package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The bond bookkeeping every {@link VillagerPet} shares, kept in {@link PetOwnershipSavedData}. The record is written
 * only on the server.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerPetBonds {

    /**
     * Returns whether the server allows animals and the villager owns fewer pets of this type than the limit.
     * Unloaded pets still count toward the limit.
     */
    public static boolean hasRoomForAnotherPet(@Nonnull ServerLevel level,
                                               @Nonnull BaseVillager owner,
                                               @Nonnull EntityType<? extends TamableAnimal> petType,
                                               int limit) {
        // With animals disabled, each new pet would be discarded before its first tick, freeing room for another
        return level.getServer().isSpawningAnimals()
                && PetOwnershipSavedData.get(level).countOf(owner.getUUID(), petType) < limit;
    }

    /**
     * Sets the pet's owner UUID to the villager's, tames it with its taming side effects, and records the bond on the
     * server.
     */
    public static void bindToVillagerOwner(@Nonnull TamableAnimal pet, @Nonnull BaseVillager owner) {
        pet.setOwnerUUID(owner.getUUID());
        pet.setTame(true, true);

        if (pet.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).bond(pet.getUUID(), owner.getUUID(), pet.getType());
        }
    }

    /**
     * Drops the pet's bond, if it has one. Does nothing on the client.
     */
    public static void releaseBondOf(@Nonnull Entity pet) {
        if (pet.level() instanceof ServerLevel serverLevel) {
            PetOwnershipSavedData.get(serverLevel).release(pet.getUUID());
        }
    }

    /**
     * Makes the pet forget its owner when it has an owner UUID but the record holds no bond for it. Does nothing on
     * the client.
     */
    public static <P extends Entity & VillagerPet> void forgetOwnerIfUnbonded(@Nonnull P pet) {
        if (!(pet.level() instanceof ServerLevel serverLevel) || pet.getOwnerUUID() == null) {
            return;
        }

        // A pet that was unloaded when its owner died still carries the owner's UUID in its saved data
        if (!PetOwnershipSavedData.get(serverLevel).isBonded(pet.getUUID())) {
            pet.forgetVillagerOwner();
        }
    }

    /**
     * Saves the state of a pet entering or leaving a level with its bond, if it has one. Both are needed, because a pet
     * teleported into an unloaded chunk enters a level and is never seen leaving it. Does nothing on the client.
     */
    public static <P extends LivingEntity & VillagerPet> void saveStateIfBonded(@Nonnull P pet) {
        if (!(pet.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        PetOwnershipSavedData record = PetOwnershipSavedData.get(serverLevel);
        if (record.isBonded(pet.getUUID())) {
            record.saveState(pet.getUUID(), PetState.captureWithDisplayTagAfterReload(pet));
        }
    }

    /**
     * The pet's state, taken from the entity when it is loaded in any dimension and otherwise as last saved with its
     * bond. Null when the pet is not loaded and has no saved state.
     */
    @Nullable
    public static PetState currentStateOf(@Nonnull MinecraftServer server, @Nonnull UUID petId) {
        VillagerPet loadedPet = findLoadedPet(server, petId);
        if (loadedPet instanceof LivingEntity) {
            return PetState.captureFrom((LivingEntity & VillagerPet) loadedPet);
        }

        return PetOwnershipSavedData.get(server).savedStateOf(petId);
    }

    /**
     * Clears the owner of each recorded pet loaded in any dimension whose owner UUID still matches the villager.
     * Drops all of the villager's bonds, including those for unloaded pets.
     */
    public static void freeAllPetsOf(@Nonnull BaseVillager owner, @Nonnull MinecraftServer server) {
        PetOwnershipSavedData record = PetOwnershipSavedData.get(server);
        for (UUID petId : record.petIdsOf(owner.getUUID())) {
            VillagerPet pet = findLoadedPet(server, petId);
            if (pet != null && owner.getUUID().equals(pet.getOwnerUUID())) {
                pet.forgetVillagerOwner();
            }
        }

        record.releaseAllOf(owner.getUUID());
    }

    @Nullable
    private static VillagerPet findLoadedPet(MinecraftServer server, UUID petId) {
        // The record spans dimensions, and a pet can travel through a portal its owner never took
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(petId) instanceof VillagerPet pet) {
                return pet;
            }
        }

        return null;
    }

}
