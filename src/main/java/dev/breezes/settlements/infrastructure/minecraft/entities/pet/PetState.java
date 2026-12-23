package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.infrastructure.minecraft.text.TranslatableNameComponents;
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
 * The custom name is null when the pet has none. The display tag is the one the pet's own class made, within
 * {@link #fitsDisplayTagLimit}, or null when there is none. It must not be changed.
 */
@Builder
public record PetState(@Nullable TranslatableName customName,
                       float health,
                       float maxHealth,
                       ResourceKey<Level> dimension,
                       BlockPos position,
                       @Nullable CompoundTag displayTag) {

    public static final int MAX_DISPLAY_TAG_BYTES = 1024;

    private static final Codec<CompoundTag> DISPLAY_TAG_CODEC = CompoundTag.CODEC.validate(tag ->
            fitsDisplayTagLimit(tag)
                    ? DataResult.success(tag)
                    : DataResult.error(() -> "A pet's display tag must be at most " + MAX_DISPLAY_TAG_BYTES + " bytes"));

    public static final Codec<PetState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.string(0, TranslatableName.MAX_LENGTH).optionalFieldOf("name")
                    .forGetter(state -> Optional.ofNullable(state.customName()).map(TranslatableName::text)),
            // Beside the text rather than in place of it, so a state saved without a key still loads
            Codec.string(1, TranslatableName.MAX_LENGTH).optionalFieldOf("name_translation_key")
                    .forGetter(state -> Optional.ofNullable(state.customName()).map(TranslatableName::translationKey)),
            Codec.FLOAT.fieldOf("health").forGetter(PetState::health),
            Codec.FLOAT.fieldOf("max_health").forGetter(PetState::maxHealth),
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(PetState::dimension),
            BlockPos.CODEC.fieldOf("position").forGetter(PetState::position),
            // Lenient, so a tag that can't be read costs the pet its appearance and not its whole state
            DISPLAY_TAG_CODEC.lenientOptionalFieldOf("display")
                    .forGetter(state -> Optional.ofNullable(state.displayTag()))
    ).apply(instance, (nameText, nameTranslationKey, health, maxHealth, dimension, position, displayTag) ->
            PetState.builder()
                    .customName(nameText.map(text -> TranslatableName.builder()
                                    .text(text)
                                    .translationKey(nameTranslationKey.orElse(null))
                                    .build())
                            .orElse(null))
                    .health(health)
                    .maxHealth(maxHealth)
                    .dimension(dimension)
                    .position(position)
                    .displayTag(displayTag.orElse(null))
                    .build()));

    public PetState {
        Validate.isTrue(displayTag == null || fitsDisplayTagLimit(displayTag),
                "displayTag must be at most %s bytes", MAX_DISPLAY_TAG_BYTES);
    }

    /**
     * The pet's state as it is now. A custom name too long for a {@link TranslatableName} is cut, and a display tag
     * over the limit is left out.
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
        Component customName = pet.getCustomName();
        return PetState.builder()
                .customName(customName == null ? null : TranslatableNameComponents.nameOf(customName))
                .health(pet.getHealth())
                .maxHealth(pet.getMaxHealth())
                .dimension(pet.level().dimension())
                .position(pet.blockPosition())
                .displayTag(displayTag.isEmpty() || !fitsDisplayTagLimit(displayTag) ? null : displayTag)
                .build();
    }

}
