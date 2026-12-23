package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import lombok.Builder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;

/**
 * What one pet was like, and where it was, at one moment.
 * <p>
 * The custom name is plain text of at most {@link #MAX_CUSTOM_NAME_LENGTH} characters, or null when the pet has none.
 * The display tag is the one the pet's own class made, within {@link #fitsDisplayTagLimit}, or null when there is none.
 * It must not be changed.
 */
@Builder
public record PetState(@Nullable String customName,
                       float health,
                       float maxHealth,
                       ResourceKey<Level> dimension,
                       BlockPos position,
                       @Nullable CompoundTag displayTag) {

    public static final int MAX_CUSTOM_NAME_LENGTH = 128;
    public static final int MAX_DISPLAY_TAG_BYTES = 1024;

    private static final Codec<CompoundTag> DISPLAY_TAG_CODEC = CompoundTag.CODEC.validate(tag ->
            fitsDisplayTagLimit(tag)
                    ? DataResult.success(tag)
                    : DataResult.error(() -> "A pet's display tag must be at most " + MAX_DISPLAY_TAG_BYTES + " bytes"));

    public static final Codec<PetState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.string(0, MAX_CUSTOM_NAME_LENGTH).optionalFieldOf("name")
                    .forGetter(state -> Optional.ofNullable(state.customName())),
            Codec.FLOAT.fieldOf("health").forGetter(PetState::health),
            Codec.FLOAT.fieldOf("max_health").forGetter(PetState::maxHealth),
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(PetState::dimension),
            BlockPos.CODEC.fieldOf("position").forGetter(PetState::position),
            // Lenient, so a tag that can't be read costs the pet its appearance and not its whole state
            DISPLAY_TAG_CODEC.lenientOptionalFieldOf("display")
                    .forGetter(state -> Optional.ofNullable(state.displayTag()))
    ).apply(instance, (customName, health, maxHealth, dimension, position, displayTag) -> PetState.builder()
            .customName(customName.orElse(null))
            .health(health)
            .maxHealth(maxHealth)
            .dimension(dimension)
            .position(position)
            .displayTag(displayTag.orElse(null))
            .build()));

    public PetState {
        Validate.isTrue(customName == null || customName.length() <= MAX_CUSTOM_NAME_LENGTH,
                "customName must be at most %s characters", MAX_CUSTOM_NAME_LENGTH);
        Validate.isTrue(displayTag == null || fitsDisplayTagLimit(displayTag),
                "displayTag must be at most %s bytes", MAX_DISPLAY_TAG_BYTES);
    }

    /**
     * The pet's state as it is now. A longer custom name is cut to {@link #MAX_CUSTOM_NAME_LENGTH} characters, and a
     * display tag over the limit is left out.
     */
    public static <P extends LivingEntity & VillagerPet> PetState captureFrom(@Nonnull P pet) {
        return captureWithDisplayTag(pet, pet.snapshotDisplayTag());
    }

    /**
     * The pet's state as {@link #captureFrom} gives it, with the display tag the pet will have when it loads
     * again.
     */
    public static <P extends LivingEntity & VillagerPet> PetState captureWithDisplayTagAfterReload(@Nonnull P pet) {
        return captureWithDisplayTag(pet, pet.snapshotDisplayTagAfterReload());
    }

    /**
     * Whether the tag takes at most {@link #MAX_DISPLAY_TAG_BYTES} by its own count.
     */
    public static boolean fitsDisplayTagLimit(@Nonnull CompoundTag displayTag) {
        return displayTag.sizeInBytes() <= MAX_DISPLAY_TAG_BYTES;
    }

    private static PetState captureWithDisplayTag(LivingEntity pet, CompoundTag displayTag) {
        return PetState.builder()
                .customName(plainNameWithinLimit(pet.getCustomName()))
                .health(pet.getHealth())
                .maxHealth(pet.getMaxHealth())
                .dimension(pet.level().dimension())
                .position(pet.blockPosition())
                .displayTag(displayTag.isEmpty() || !fitsDisplayTagLimit(displayTag) ? null : displayTag)
                .build();
    }

    @Nullable
    private static String plainNameWithinLimit(@Nullable Component customName) {
        if (customName == null) {
            return null;
        }

        String plainName = customName.getString();
        if (plainName.length() <= MAX_CUSTOM_NAME_LENGTH) {
            return plainName;
        }

        // Cutting between the two halves of a surrogate pair would leave an unprintable character
        int end = Character.isHighSurrogate(plainName.charAt(MAX_CUSTOM_NAME_LENGTH - 1))
                ? MAX_CUSTOM_NAME_LENGTH - 1
                : MAX_CUSTOM_NAME_LENGTH;
        return plainName.substring(0, end);
    }

}
