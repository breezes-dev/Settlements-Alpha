package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.pets.VillagerListedPet;
import dev.breezes.settlements.application.ui.book.pets.VillagerListedPetState;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetCountLimitEntry;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsLimits;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.domain.animal.PetCountLimit;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetState;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounterException;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VillagerPetsSnapshotCodecTest {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("test", "thing");

    @Test
    void roundtrip_knownAndUnknownStatesAndOptionalValues_preservesSnapshot() {
        // Arrange
        VillagerPetsSnapshot input = VillagerPetsSnapshot.builder()
                .pets(List.of(
                        pet(1, state(TranslatableName.untranslated("Biscuit"),
                                new BlockPos(-30_000_000, -64, 30_000_000))),
                        pet(2, state(null, null)),
                        pet(3, null)))
                .petsLeftOut(4)
                .countLimits(List.of(countLimitEntry(Expertise.values()[1], 1), countLimitEntry(null, 0)))
                .build();

        // Act & Assert
        assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_fullPetListAndLongestName_preservesSnapshot() {
        // Arrange
        TranslatableName longestName = TranslatableName.builder()
                .text("\u732b".repeat(TranslatableName.MAX_LENGTH))
                .translationKey("\u72d7".repeat(TranslatableName.MAX_LENGTH))
                .build();
        VillagerPetsSnapshot input = VillagerPetsSnapshot.builder()
                .pets(IntStream.range(0, VillagerPetsLimits.MAX_PETS)
                        .mapToObj(index -> pet(index, state(longestName, BlockPos.ZERO)))
                        .toList())
                .petsLeftOut(1)
                .countLimits(List.of())
                .build();

        // Act & Assert
        assertEquals(input, roundtrip(input));
    }

    @Test
    void read_petListedTwice_isRejected() {
        // Arrange: the page keys its rows by pet, so a repeated one would crash it as it draws
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(2);
        for (int copy = 0; copy < 2; copy++) {
            buffer.writeUUID(new UUID(0L, 1L));
            buffer.writeUtf(ID.toString());
            buffer.writeBoolean(false);
        }
        buffer.writeVarInt(0);
        buffer.writeVarInt(0);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> VillagerPetsSnapshotCodec.read(buffer));
    }

    @Test
    void read_petCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(VillagerPetsLimits.MAX_PETS + 1);

        // Act & Assert
        assertThrows(DecoderException.class, () -> VillagerPetsSnapshotCodec.read(buffer));
    }

    @Test
    void read_countLimitCountPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(0);
        buffer.writeVarInt(0);
        buffer.writeVarInt(VillagerPetsLimits.MAX_COUNT_LIMITS + 1);

        // Act & Assert
        assertThrows(DecoderException.class, () -> VillagerPetsSnapshotCodec.read(buffer));
    }

    @Test
    void read_namePastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(1);
        buffer.writeUUID(new UUID(0L, 1L));
        buffer.writeUtf(ID.toString());
        buffer.writeBoolean(true);
        buffer.writeBoolean(true);
        buffer.writeUtf("n".repeat(TranslatableName.MAX_LENGTH + 1));

        // Act & Assert
        assertThrows(DecoderException.class, () -> VillagerPetsSnapshotCodec.read(buffer));
    }

    @Test
    void roundtrip_largestDisplayTagOfTheSmallestEntries_preservesSnapshot() {
        // Arrange: reading a tag counts extra for every entry, so this one comes closest to the reader's limit
        CompoundTag displayTag = new CompoundTag();
        for (int entry = 0; PetState.fitsDisplayTagLimit(displayTag); entry++) {
            displayTag.putBoolean("k" + entry, true);
        }
        displayTag.remove("k" + (displayTag.size() - 1));
        VillagerPetsSnapshot input = snapshotOfPetWithDisplayTag(displayTag);

        // Act & Assert
        assertEquals(input, roundtrip(input));
    }

    @Test
    void write_displayTagPastCap_isRejected() {
        // Arrange
        VillagerPetsSnapshot input = snapshotOfPetWithDisplayTag(
                displayTagWithCoatOfLength(PetState.MAX_DISPLAY_TAG_BYTES));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> roundtrip(input));
    }

    @Test
    void read_displayTagFarPastCap_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        writeOnePetUpToItsDisplayTag(buffer);
        buffer.writeNbt(displayTagWithCoatOfLength(2 * PetState.MAX_DISPLAY_TAG_BYTES));

        // Act & Assert
        assertThrows(NbtAccounterException.class, () -> VillagerPetsSnapshotCodec.read(buffer));
    }

    @Test
    void read_displayTagThatIsNotACompound_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        writeOnePetUpToItsDisplayTag(buffer);
        buffer.writeNbt(StringTag.valueOf("spotted"));

        // Act & Assert
        assertThrows(DecoderException.class, () -> VillagerPetsSnapshotCodec.read(buffer));
    }

    private static void writeOnePetUpToItsDisplayTag(FriendlyByteBuf buffer) {
        buffer.writeVarInt(1);
        buffer.writeUUID(new UUID(0L, 1L));
        buffer.writeUtf(ID.toString());
        // A known state with no name, its two healths, and no position
        buffer.writeBoolean(true);
        buffer.writeBoolean(false);
        buffer.writeFloat(1.0F);
        buffer.writeFloat(1.0F);
        buffer.writeBoolean(false);
    }

    private static VillagerPetsSnapshot snapshotOfPetWithDisplayTag(CompoundTag displayTag) {
        return VillagerPetsSnapshot.builder()
                .pets(List.of(pet(1, VillagerListedPetState.builder()
                        .health(1)
                        .maxHealth(1)
                        .displayTag(displayTag)
                        .build())))
                .petsLeftOut(0)
                .countLimits(List.of())
                .build();
    }

    private static CompoundTag displayTagWithCoatOfLength(int length) {
        CompoundTag displayTag = new CompoundTag();
        displayTag.putString("coat", "c".repeat(length));
        return displayTag;
    }

    private static VillagerListedPet pet(int petNumber, VillagerListedPetState state) {
        return VillagerListedPet.builder().petId(new UUID(0L, petNumber)).petTypeId(ID).state(state).build();
    }

    private static VillagerListedPetState state(TranslatableName customName, BlockPos position) {
        return VillagerListedPetState.builder()
                .customName(customName)
                .health(3.5F)
                .maxHealth(20)
                .position(position)
                .displayTag(displayTagWithCoatOfLength(1))
                .build();
    }

    private static VillagerPetCountLimitEntry countLimitEntry(Expertise nextRaise, int added) {
        return VillagerPetCountLimitEntry.builder()
                .iconItemId(ID)
                .petTypeId(ID)
                .countLimit(PetCountLimit.builder()
                        .keptCount(3)
                        .limit(2)
                        .nextRaiseExpertise(nextRaise)
                        .addedAtNextRaise(added)
                        .build())
                .build();
    }

    private static VillagerPetsSnapshot roundtrip(VillagerPetsSnapshot snapshot) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        VillagerPetsSnapshotCodec.write(buffer, snapshot);
        return VillagerPetsSnapshotCodec.read(buffer);
    }

}
