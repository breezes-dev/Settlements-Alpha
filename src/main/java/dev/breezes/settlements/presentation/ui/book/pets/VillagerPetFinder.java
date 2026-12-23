package dev.breezes.settlements.presentation.ui.book.pets;

import dev.breezes.settlements.di.ClientScope;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPet;
import dev.breezes.settlements.infrastructure.minecraft.mixins.LevelMixin;
import dev.breezes.settlements.infrastructure.rendering.highlight.FoundPetHighlightProvider;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Points the player to a villager's pet on this client alone, with an outline, an action bar message, and a sound from
 * the pet's direction. A pet can be found while it is alive in the client's level.
 */
@ClientSide
@ClientScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerPetFinder {

    /**
     * The farthest from the player's ears that a found pet's sound plays, in blocks. It is well inside the sound's
     * hearing range, and still clearly to one side.
     */
    private static final double FARTHEST_SOUND_DISTANCE = 6.0;

    private final FoundPetHighlightProvider foundPetHighlight;

    /**
     * Whether the pet with the entity UUID can be found now. It allocates nothing.
     */
    public static boolean canFind(@Nonnull UUID petId) {
        return findAliveInClientLevel(petId) instanceof VillagerPet;
    }

    /**
     * Outlines the pet with the entity UUID, says in the action bar that it glows, and plays its petting sound from its
     * direction. Does nothing when the pet can't be found.
     *
     * @return whether the pet was found
     */
    public boolean find(@Nonnull UUID petId) {
        Entity entity = findAliveInClientLevel(petId);
        if (!(entity instanceof VillagerPet pet)) {
            return false;
        }

        this.foundPetHighlight.highlight(entity);
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.translatable("ui.settlements.book.pets.now_glowing",
                    entity.getName()), true);
        }

        // Sounds are heard from the camera, which stands away from the player's head in third person
        Vec3 ears = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 soundPosition = positionToward(entity.position(), ears, FARTHEST_SOUND_DISTANCE);
        entity.level().playLocalSound(soundPosition.x, soundPosition.y, soundPosition.z, pet.getPettingSound(),
                SoundSource.NEUTRAL, 1.0F, 1.0F, false);
        return true;
    }

    /**
     * The target's position, or the point at the farthest distance from the origin on the way to a target beyond it.
     */
    static Vec3 positionToward(@Nonnull Vec3 target, @Nonnull Vec3 origin, double farthestDistance) {
        double distance = origin.distanceTo(target);
        if (distance <= farthestDistance) {
            return target;
        }
        return origin.lerp(target, farthestDistance / distance);
    }

    @Nullable
    private static Entity findAliveInClientLevel(UUID petId) {
        if (!(Minecraft.getInstance().level instanceof LevelMixin levelAccessor)) {
            return null;
        }
        Entity entity = levelAccessor.invokeGetEntities().get(petId);
        if (entity == null || !entity.isAlive()) {
            return null;
        }
        return entity;
    }

}
