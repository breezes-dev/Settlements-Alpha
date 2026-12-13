package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.goods.VillagerGoodsLimits;
import dev.breezes.settlements.application.ui.book.goods.VillagerNeed;
import dev.breezes.settlements.application.ui.book.goods.VillagerSellableOffer;
import dev.breezes.settlements.application.ui.book.goods.VillagerSupplyDemandSnapshot;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.economy.catalog.ItemMatchCodec;
import io.netty.handler.codec.DecoderException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.FriendlyByteBuf;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Wire codec for {@link VillagerSupplyDemandSnapshot}. The decoder rejects list lengths outside their bounds, needs
 * with no choices, shortfalls below 1, and sellable item counts below 0.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerSupplyDemandSnapshotCodec {

    public static VillagerSupplyDemandSnapshot read(@Nonnull FriendlyByteBuf buffer) {
        int offerCount = readCount(buffer, VillagerGoodsLimits.MAX_OFFERS, "offer");
        List<VillagerSellableOffer> offers = new ArrayList<>(offerCount);
        for (int i = 0; i < offerCount; i++) {
            ItemMatch match = ItemMatchCodec.STREAM_CODEC.decode(buffer);
            int sellableNow = buffer.readVarInt();
            if (sellableNow < 0) {
                throw new DecoderException("Offer sellableNow " + sellableNow + " is below 0");
            }
            offers.add(VillagerSellableOffer.builder()
                    .match(match)
                    .sellableNow(sellableNow)
                    .build());
        }

        int needCount = readCount(buffer, VillagerGoodsLimits.MAX_NEEDS, "need");
        List<VillagerNeed> needs = new ArrayList<>(needCount);
        for (int i = 0; i < needCount; i++) {
            needs.add(readNeed(buffer));
        }
        return new VillagerSupplyDemandSnapshot(offers, needs);
    }

    public static void write(@Nonnull FriendlyByteBuf buffer, @Nonnull VillagerSupplyDemandSnapshot snapshot) {
        Validate.isTrue(snapshot.offers().size() <= VillagerGoodsLimits.MAX_OFFERS,
                "offer count %s is past the limit", snapshot.offers().size());
        Validate.isTrue(snapshot.needs().size() <= VillagerGoodsLimits.MAX_NEEDS,
                "need count %s is past the limit", snapshot.needs().size());

        buffer.writeVarInt(snapshot.offers().size());
        for (VillagerSellableOffer offer : snapshot.offers()) {
            ItemMatchCodec.STREAM_CODEC.encode(buffer, offer.match());
            buffer.writeVarInt(offer.sellableNow());
        }

        buffer.writeVarInt(snapshot.needs().size());
        for (VillagerNeed need : snapshot.needs()) {
            writeNeed(buffer, need);
        }
    }

    private static VillagerNeed readNeed(FriendlyByteBuf buffer) {
        int choiceCount = readCount(buffer, VillagerGoodsLimits.MAX_NEED_CHOICES, "need choice");
        if (choiceCount < 1) {
            throw new DecoderException("A need has no choices");
        }
        List<ItemMatch> choices = new ArrayList<>(choiceCount);
        for (int i = 0; i < choiceCount; i++) {
            choices.add(ItemMatchCodec.STREAM_CODEC.decode(buffer));
        }

        Integer shortfall = null;
        if (buffer.readBoolean()) {
            shortfall = buffer.readVarInt();
            if (shortfall < 1) {
                throw new DecoderException("Need shortfall " + shortfall + " is below 1");
            }
        }
        return VillagerNeed.builder()
                .choices(choices)
                .shortfall(shortfall)
                .build();
    }

    private static void writeNeed(FriendlyByteBuf buffer, VillagerNeed need) {
        Validate.isTrue(need.choices().size() <= VillagerGoodsLimits.MAX_NEED_CHOICES,
                "need choice count %s is past the limit", need.choices().size());
        buffer.writeVarInt(need.choices().size());
        for (ItemMatch choice : need.choices()) {
            ItemMatchCodec.STREAM_CODEC.encode(buffer, choice);
        }

        buffer.writeBoolean(need.shortfall() != null);
        if (need.shortfall() != null) {
            buffer.writeVarInt(need.shortfall());
        }
    }

    private static int readCount(FriendlyByteBuf buffer, int maxCount, String elementName) {
        int count = buffer.readVarInt();
        // Bound list allocations before reading any elements
        if (count < 0 || count > maxCount) {
            throw new DecoderException("The " + elementName + " count " + count + " is outside 0 through " + maxCount);
        }
        return count;
    }

}
