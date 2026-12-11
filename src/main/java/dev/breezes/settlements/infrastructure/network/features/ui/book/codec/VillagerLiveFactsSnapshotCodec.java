package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.VillagerHungerCategory;
import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.domain.personality.OriginType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerLiveFactsSnapshotCodec {

    public static VillagerLiveFactsSnapshot read(@Nonnull FriendlyByteBuf buffer) {
        return VillagerLiveFactsSnapshot.builder()
                .origin(buffer.readEnum(OriginType.class))
                .hungerCategory(buffer.readEnum(VillagerHungerCategory.class))
                .hungerPercent(buffer.readInt())
                .reputation(buffer.readInt())
                .bedPos(readNullableBlockPos(buffer))
                .jobSitePos(readNullableBlockPos(buffer))
                .bellPos(readNullableBlockPos(buffer))
                .tradeExperience(buffer.readInt())
                .build();
    }

    public static void write(@Nonnull FriendlyByteBuf buffer, @Nonnull VillagerLiveFactsSnapshot snapshot) {
        buffer.writeEnum(snapshot.origin());
        buffer.writeEnum(snapshot.hungerCategory());
        buffer.writeInt(snapshot.hungerPercent());
        buffer.writeInt(snapshot.reputation());
        writeNullableBlockPos(buffer, snapshot.bedPos());
        writeNullableBlockPos(buffer, snapshot.jobSitePos());
        writeNullableBlockPos(buffer, snapshot.bellPos());
        buffer.writeInt(snapshot.tradeExperience());
    }

    @Nullable
    private static BlockPos readNullableBlockPos(@Nonnull FriendlyByteBuf buffer) {
        boolean present = buffer.readBoolean();
        return present ? buffer.readBlockPos() : null;
    }

    private static void writeNullableBlockPos(@Nonnull FriendlyByteBuf buffer, @Nullable BlockPos pos) {
        buffer.writeBoolean(pos != null);
        if (pos != null) {
            buffer.writeBlockPos(pos);
        }
    }

}
