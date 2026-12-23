package dev.breezes.settlements.infrastructure.minecraft.attachments;

import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingStatus;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * The wire format for founding statuses at unclaimed bells.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SettlementFoundingStatusCodec {

    // Stage ordinals are part of the wire format, so reordering the stages requires a network version bump
    private static final StreamCodec<FriendlyByteBuf, SettlementFoundingStatus> STATUS_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SettlementFoundingStatus::unassignedVillagers,
            NeoForgeStreamCodecs.enumCodec(SettlementFoundingStatus.Stage.class), SettlementFoundingStatus::stage,
            ByteBufCodecs.VAR_INT, SettlementFoundingStatus::membersOfOtherSettlements,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC),
            status -> Optional.ofNullable(status.sharedOtherSettlementId()),
            (unassigned, stage, members, sharedId) -> SettlementFoundingStatus.builder()
                    .unassignedVillagers(unassigned)
                    .stage(stage)
                    .membersOfOtherSettlements(members)
                    .sharedOtherSettlementId(sharedId.orElse(null))
                    .build());

    /**
     * The statuses of the bells in a chunk, by bell position. Decodes to an unmodifiable map.
     */
    public static final StreamCodec<FriendlyByteBuf, Map<BlockPos, SettlementFoundingStatus>> BY_BELL_STREAM_CODEC =
            ByteBufCodecs
                    .<FriendlyByteBuf, BlockPos, SettlementFoundingStatus, Map<BlockPos, SettlementFoundingStatus>>map(
                            HashMap::new, BlockPos.STREAM_CODEC, STATUS_CODEC)
                    .map(Map::copyOf, Function.identity());

}
