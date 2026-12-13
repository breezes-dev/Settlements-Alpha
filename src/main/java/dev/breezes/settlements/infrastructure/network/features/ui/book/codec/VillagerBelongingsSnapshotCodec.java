package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.goods.VillagerBelongingsSnapshot;
import dev.breezes.settlements.application.ui.book.goods.VillagerGoodsLimits;
import dev.breezes.settlements.application.ui.book.goods.VillagerPackKind;
import dev.breezes.settlements.infrastructure.network.codec.BackpackEntryListCodec;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.RegistryFriendlyByteBuf;

import javax.annotation.Nonnull;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerBelongingsSnapshotCodec {

    public static VillagerBelongingsSnapshot read(@Nonnull RegistryFriendlyByteBuf buffer) {
        int purseEmeralds = buffer.readVarInt();
        List<VillagerPackKind> kinds = BackpackEntryListCodec.read(buffer, VillagerGoodsLimits.MAX_PACK_KINDS,
                VillagerPackKind::new);
        int kindsLeftOut = buffer.readVarInt();
        return VillagerBelongingsSnapshot.builder()
                .purseEmeralds(purseEmeralds)
                .kinds(kinds)
                .kindsLeftOut(kindsLeftOut)
                .build();
    }

    public static void write(@Nonnull RegistryFriendlyByteBuf buffer, @Nonnull VillagerBelongingsSnapshot snapshot) {
        buffer.writeVarInt(snapshot.purseEmeralds());
        BackpackEntryListCodec.write(buffer, snapshot.kinds().stream().map(VillagerPackKind::entry).toList(),
                VillagerGoodsLimits.MAX_PACK_KINDS);
        buffer.writeVarInt(snapshot.kindsLeftOut());
    }

}
