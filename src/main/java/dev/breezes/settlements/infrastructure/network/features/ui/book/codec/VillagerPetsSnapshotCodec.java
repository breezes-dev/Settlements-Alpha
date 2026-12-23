package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.application.ui.book.pets.VillagerListedPetState;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetCountLimitEntry;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsLimits;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.domain.animal.PetCountLimit;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetState;
import io.netty.handler.codec.DecoderException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Codec for a Pets snapshot. String lengths, list counts, and tag sizes are bounded on write and read.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerPetsSnapshotCodec {

    public static VillagerPetsSnapshot read(@Nonnull FriendlyByteBuf buffer) {
        int petCount = readCount(buffer, VillagerPetsLimits.MAX_PETS, "pet");
        List<VillagerListedPet> pets = new ArrayList<>(petCount);
        for (int i = 0; i < petCount; i++) {
            pets.add(readPet(buffer));
        }

        int petsLeftOut = buffer.readVarInt();

        int countLimitCount = readCount(buffer, VillagerPetsLimits.MAX_COUNT_LIMITS, "count limit");
        List<VillagerPetCountLimitEntry> countLimits = new ArrayList<>(countLimitCount);
        for (int i = 0; i < countLimitCount; i++) {
            countLimits.add(readCountLimit(buffer));
        }

        return VillagerPetsSnapshot.builder()
                .pets(pets)
                .petsLeftOut(petsLeftOut)
                .countLimits(countLimits)
                .build();
    }

    public static void write(@Nonnull FriendlyByteBuf buffer, @Nonnull VillagerPetsSnapshot snapshot) {
        writeCount(buffer, snapshot.pets().size(), VillagerPetsLimits.MAX_PETS, "pet");
        for (VillagerListedPet pet : snapshot.pets()) {
            writePet(buffer, pet);
        }

        buffer.writeVarInt(snapshot.petsLeftOut());

        writeCount(buffer, snapshot.countLimits().size(), VillagerPetsLimits.MAX_COUNT_LIMITS, "count limit");
        for (VillagerPetCountLimitEntry entry : snapshot.countLimits()) {
            writeCountLimit(buffer, entry);
        }
    }

    private static VillagerListedPet readPet(FriendlyByteBuf buffer) {
        return VillagerListedPet.builder()
                .petId(buffer.readUUID())
                .petTypeId(readId(buffer))
                .state(buffer.readBoolean() ? readState(buffer) : null)
                .build();
    }

    private static void writePet(FriendlyByteBuf buffer, VillagerListedPet pet) {
        buffer.writeUUID(pet.petId());
        writeId(buffer, pet.petTypeId());
        buffer.writeBoolean(pet.state() != null);
        if (pet.state() != null) {
            writeState(buffer, pet.state());
        }
    }

    private static VillagerListedPetState readState(FriendlyByteBuf buffer) {
        String customName = buffer.readBoolean() ? buffer.readUtf(PetState.MAX_CUSTOM_NAME_LENGTH) : null;
        return VillagerListedPetState.builder()
                .customName(customName)
                .health(buffer.readFloat())
                .maxHealth(buffer.readFloat())
                .position(buffer.readBoolean() ? buffer.readBlockPos() : null)
                .displayTag(readDisplayTag(buffer))
                .build();
    }

    private static void writeState(FriendlyByteBuf buffer, VillagerListedPetState state) {
        buffer.writeBoolean(state.customName() != null);
        if (state.customName() != null) {
            buffer.writeUtf(state.customName(), PetState.MAX_CUSTOM_NAME_LENGTH);
        }
        buffer.writeFloat(state.health());
        buffer.writeFloat(state.maxHealth());
        buffer.writeBoolean(state.position() != null);
        if (state.position() != null) {
            buffer.writeBlockPos(state.position());
        }
        Validate.isTrue(state.displayTag() == null || PetState.fitsDisplayTagLimit(state.displayTag()),
                "A pet's display tag must be at most %s bytes", PetState.MAX_DISPLAY_TAG_BYTES);
        buffer.writeNbt(state.displayTag());
    }

    @Nullable
    private static CompoundTag readDisplayTag(FriendlyByteBuf buffer) {
        // Reading counts a few bytes more per entry than a tag's own count, so a tag at the limit needs some to spare
        Tag tag = FriendlyByteBuf.readNbt(buffer, NbtAccounter.create(2L * PetState.MAX_DISPLAY_TAG_BYTES));
        if (tag == null) {
            return null;
        }
        if (!(tag instanceof CompoundTag displayTag)) {
            throw new DecoderException("A pet's display tag is not a compound tag");
        }
        return displayTag;
    }

    private static VillagerPetCountLimitEntry readCountLimit(FriendlyByteBuf buffer) {
        ResourceLocation iconItemId = readId(buffer);
        ResourceLocation petTypeId = readId(buffer);
        int keptCount = buffer.readVarInt();
        int limit = buffer.readVarInt();
        Expertise nextRaiseExpertise = buffer.readBoolean() ? buffer.readEnum(Expertise.class) : null;
        return VillagerPetCountLimitEntry.builder()
                .iconItemId(iconItemId)
                .petTypeId(petTypeId)
                .countLimit(PetCountLimit.builder()
                        .keptCount(keptCount)
                        .limit(limit)
                        .nextRaiseExpertise(nextRaiseExpertise)
                        .addedAtNextRaise(buffer.readVarInt())
                        .build())
                .build();
    }

    private static void writeCountLimit(FriendlyByteBuf buffer, VillagerPetCountLimitEntry entry) {
        writeId(buffer, entry.iconItemId());
        writeId(buffer, entry.petTypeId());
        PetCountLimit countLimit = entry.countLimit();
        buffer.writeVarInt(countLimit.keptCount());
        buffer.writeVarInt(countLimit.limit());
        buffer.writeBoolean(countLimit.nextRaiseExpertise() != null);
        if (countLimit.nextRaiseExpertise() != null) {
            buffer.writeEnum(countLimit.nextRaiseExpertise());
        }
        buffer.writeVarInt(countLimit.addedAtNextRaise());
    }

    private static ResourceLocation readId(FriendlyByteBuf buffer) {
        return ResourceLocation.parse(buffer.readUtf(VillagerPetsLimits.MAX_ID_LENGTH));
    }

    private static void writeId(FriendlyByteBuf buffer, ResourceLocation id) {
        buffer.writeUtf(id.toString(), VillagerPetsLimits.MAX_ID_LENGTH);
    }

    private static int readCount(FriendlyByteBuf buffer, int maxCount, String elementName) {
        int count = buffer.readVarInt();
        // Bound list allocations before reading any elements
        if (count < 0 || count > maxCount) {
            throw new DecoderException("Pets " + elementName + " count " + count + " is outside 0 through " + maxCount);
        }
        return count;
    }

    private static void writeCount(FriendlyByteBuf buffer, int count, int maxCount, String elementName) {
        Validate.isTrue(count <= maxCount, "Pets " + elementName + " count " + count + " exceeds " + maxCount);
        buffer.writeVarInt(count);
    }

}
