package dev.breezes.settlements.infrastructure.minecraft.attachments;

import dev.breezes.settlements.application.ai.behavior.teardown.BlockTeardownObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.ResetFurnaceLitObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.RestoreBlockObligation;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BlockTeardownAttachmentCodecTest {

    @Test
    void stateCodec_roundTripsEveryKindOfRecord() {
        // Arrange
        // Distinct block IDs expose a swap on just one side of the round trip
        List<BlockTeardownObligation> records = List.of(
                new RestoreBlockObligation(new BlockPos(1, -60, 3), ResourceLocation.withDefaultNamespace("cauldron"),
                        ResourceLocation.withDefaultNamespace("water_cauldron")),
                new ResetFurnaceLitObligation(new BlockPos(-4, 70, 6), ResourceLocation.withDefaultNamespace("smoker")));

        // Act
        Tag stored = BlockTeardownAttachmentCodec.STATE_CODEC.encodeStart(NbtOps.INSTANCE, records).getOrThrow();
        List<BlockTeardownObligation> loaded = BlockTeardownAttachmentCodec.STATE_CODEC.parse(NbtOps.INSTANCE, stored).getOrThrow();

        // Assert
        assertEquals(records, loaded);
    }

    @Test
    void stateCodec_dropsOnlyTheUnreadableRecord() {
        // Arrange
        BlockTeardownObligation readable = new ResetFurnaceLitObligation(new BlockPos(-4, 70, 6),
                ResourceLocation.withDefaultNamespace("smoker"));
        ListTag stored = (ListTag) BlockTeardownAttachmentCodec.STATE_CODEC
                .encodeStart(NbtOps.INSTANCE, List.of(readable)).getOrThrow();
        CompoundTag unknownType = new CompoundTag();
        unknownType.putString("type", "removed_type");
        stored.addFirst(unknownType);

        // Act
        List<BlockTeardownObligation> loaded = BlockTeardownAttachmentCodec.STATE_CODEC.parse(NbtOps.INSTANCE, stored).getOrThrow();

        // Assert
        assertEquals(List.of(readable), loaded);
    }

}
