package dev.breezes.settlements.infrastructure.minecraft.attachments;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.breezes.settlements.application.ai.behavior.teardown.BlockTeardownObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.ResetFurnaceLitObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.RestoreBlockObligation;
import dev.breezes.settlements.shared.codec.ListCodecs;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BlockTeardownAttachmentCodec {

    private static final String RESET_FURNACE_LIT = "reset_furnace_lit";
    private static final String RESTORE_BLOCK = "restore_block";

    private static final MapCodec<ResetFurnaceLitObligation> RESET_FURNACE_LIT_CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    BlockPos.CODEC.fieldOf("pos").forGetter(ResetFurnaceLitObligation::pos),
                    ResourceLocation.CODEC.fieldOf("furnace_block").forGetter(ResetFurnaceLitObligation::furnaceBlockId)
            ).apply(instance, ResetFurnaceLitObligation::new));

    private static final MapCodec<RestoreBlockObligation> RESTORE_BLOCK_CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    BlockPos.CODEC.fieldOf("pos").forGetter(RestoreBlockObligation::pos),
                    ResourceLocation.CODEC.fieldOf("restore_block").forGetter(RestoreBlockObligation::restoreBlockId),
                    ResourceLocation.CODEC.fieldOf("owned_block").forGetter(RestoreBlockObligation::ownedBlockId)
            ).apply(instance, RestoreBlockObligation::new));

    private static final Codec<BlockTeardownObligation> RECORD_CODEC = Codec.STRING.dispatch(
            "type",
            BlockTeardownAttachmentCodec::typeKeyOf,
            BlockTeardownAttachmentCodec::codecForTypeKey);

    // A chunk can hold records for several blocks, and one unreadable record must not cost the others theirs
    public static final Codec<List<BlockTeardownObligation>> STATE_CODEC = ListCodecs.lenient(RECORD_CODEC, "block teardown record");

    private static String typeKeyOf(BlockTeardownObligation obligation) {
        return switch (obligation) {
            case ResetFurnaceLitObligation ignored -> RESET_FURNACE_LIT;
            case RestoreBlockObligation ignored -> RESTORE_BLOCK;
        };
    }

    private static MapCodec<? extends BlockTeardownObligation> codecForTypeKey(String typeKey) {
        return switch (typeKey) {
            case RESET_FURNACE_LIT -> RESET_FURNACE_LIT_CODEC;
            case RESTORE_BLOCK -> RESTORE_BLOCK_CODEC;
            default -> throw new IllegalArgumentException("Unknown block teardown type key: '" + typeKey + "'");
        };
    }

}
