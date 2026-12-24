package dev.breezes.settlements.application.ai.behavior.teardown;

import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Drops a leash attached by a villager. The original holder must still match so a leash tied to a fence or taken
 * over by a player survives cleanup.
 * <p>
 * The holder is recorded on the animal, which is saved together with its leash.
 *
 * @param animalPos the animal's position when leashed, even if the animal has since moved
 */
public record DropLeashObligation(UUID animalId,
                                  UUID holderId,
                                  BlockPos animalPos) implements TeardownObligation {

    @Override
    public BlockPos targetPos() {
        return this.animalPos;
    }

    @Override
    public boolean stillValid(@Nonnull ServerLevel level) {
        Animal animal = this.findLoadedAnimal(level);
        if (animal == null) {
            return false;
        }

        Entity leashHolder = animal.getLeashHolder();
        return leashHolder != null && this.holderId.equals(leashHolder.getUUID());
    }

    @Override
    public void discharge(@Nonnull ServerLevel level) {
        Animal animal = this.findLoadedAnimal(level);
        if (animal == null) {
            return;
        }

        animal.dropLeash(true, false);
    }

    @Override
    public void writeRecord(@Nonnull ServerLevel level) {
        Animal animal = this.findLoadedAnimal(level);
        if (animal == null) {
            return;
        }

        animal.setData(AttachmentRegistry.LEASH_TEARDOWN_RECORD, this.holderId);
    }

    @Override
    public void eraseRecord(@Nonnull ServerLevel level) {
        Animal animal = this.findLoadedAnimal(level);
        if (animal == null) {
            return;
        }

        // Another villager may have leashed the animal since, and its record must stay
        UUID recordedHolderId = animal.getExistingDataOrNull(AttachmentRegistry.LEASH_TEARDOWN_RECORD);
        if (this.holderId.equals(recordedHolderId)) {
            animal.removeData(AttachmentRegistry.LEASH_TEARDOWN_RECORD);
        }
    }

    @Override
    public String describe() {
        return "drop leash on animal " + this.animalId + " held by " + this.holderId + " at " + this.animalPos.toShortString();
    }

    @Nullable
    private Animal findLoadedAnimal(ServerLevel level) {
        if (!(level.getEntity(this.animalId) instanceof Animal animal)) {
            return null;
        }

        return animal;
    }

}
