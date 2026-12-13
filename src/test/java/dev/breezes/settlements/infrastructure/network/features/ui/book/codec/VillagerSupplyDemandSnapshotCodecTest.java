package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.goods.VillagerGoodsLimits;
import dev.breezes.settlements.application.ui.book.goods.VillagerNeed;
import dev.breezes.settlements.application.ui.book.goods.VillagerSellableOffer;
import dev.breezes.settlements.application.ui.book.goods.VillagerSupplyDemandSnapshot;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.economy.catalog.ItemMatchCodec;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class VillagerSupplyDemandSnapshotCodecTest {

    private static final ItemMatch WHEAT = new ItemMatch.ItemRef(ResourceLocation.parse("minecraft:wheat"));
    private static final ItemMatch SEEDS = new ItemMatch.TagRef(
            TagKey.create(Registries.ITEM, ResourceLocation.parse("settlements:seeds")));
    private static final ItemMatch BREAD = new ItemMatch.ItemRef(ResourceLocation.parse("minecraft:bread"));

    @Test
    void roundtrip_itemAndTagOffersWithAndWithoutStock_preservesSnapshot() {
        // Arrange
        VillagerSupplyDemandSnapshot input = new VillagerSupplyDemandSnapshot(List.of(
                VillagerSellableOffer.builder().match(WHEAT).sellableNow(12).build(),
                VillagerSellableOffer.builder().match(SEEDS).sellableNow(0).build()), List.of());

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_needsWithSeveralChoicesAndWithNoShortfall_preservesSnapshot() {
        // Arrange
        VillagerSupplyDemandSnapshot input = new VillagerSupplyDemandSnapshot(List.of(), List.of(
                VillagerNeed.builder().choices(List.of(BREAD)).shortfall(3).build(),
                VillagerNeed.builder().choices(List.of(WHEAT, SEEDS, BREAD)).shortfall(9).build(),
                VillagerNeed.builder().choices(List.of(SEEDS)).build()));

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_emptyLists_preservesSnapshot() {
        // Arrange
        VillagerSupplyDemandSnapshot input = new VillagerSupplyDemandSnapshot(List.of(), List.of());

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_everyListExactlyAtItsLimit_preservesSnapshot() {
        // Arrange
        List<VillagerSellableOffer> offers = new ArrayList<>();
        for (int i = 0; i < VillagerGoodsLimits.MAX_OFFERS; i++) {
            offers.add(VillagerSellableOffer.builder().match(WHEAT).sellableNow(i).build());
        }
        List<ItemMatch> choices = new ArrayList<>();
        for (int i = 0; i < VillagerGoodsLimits.MAX_NEED_CHOICES; i++) {
            choices.add(WHEAT);
        }
        List<VillagerNeed> needs = new ArrayList<>();
        for (int i = 0; i < VillagerGoodsLimits.MAX_NEEDS; i++) {
            needs.add(VillagerNeed.builder().choices(choices).shortfall(i + 1).build());
        }
        VillagerSupplyDemandSnapshot input = new VillagerSupplyDemandSnapshot(offers, needs);

        // Act & Assert
        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void read_offerCountPastItsLimit_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = newBuffer();
        buffer.writeVarInt(VillagerGoodsLimits.MAX_OFFERS + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerSupplyDemandSnapshotCodec.read(buffer));
    }

    @Test
    void read_negativeOfferCount_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = newBuffer();
        buffer.writeVarInt(-1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerSupplyDemandSnapshotCodec.read(buffer));
    }

    @Test
    void read_needCountPastItsLimit_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = newBuffer();
        buffer.writeVarInt(0);
        buffer.writeVarInt(VillagerGoodsLimits.MAX_NEEDS + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerSupplyDemandSnapshotCodec.read(buffer));
    }

    @Test
    void read_choiceCountPastItsLimit_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = bufferWithZeroOffersAndOneNeedCount();
        buffer.writeVarInt(VillagerGoodsLimits.MAX_NEED_CHOICES + 1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerSupplyDemandSnapshotCodec.read(buffer));
    }

    @Test
    void read_needWithNoChoices_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = bufferWithZeroOffersAndOneNeedCount();
        buffer.writeVarInt(0);
        buffer.writeBoolean(false);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerSupplyDemandSnapshotCodec.read(buffer));
    }

    @Test
    void read_zeroShortfall_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = bufferWithZeroOffersAndOneNeedCount();
        buffer.writeVarInt(1);
        ItemMatchCodec.STREAM_CODEC.encode(buffer, WHEAT);
        buffer.writeBoolean(true);
        buffer.writeVarInt(0);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerSupplyDemandSnapshotCodec.read(buffer));
    }

    @Test
    void read_negativeCountToSell_isRejected() {
        // Arrange
        FriendlyByteBuf buffer = newBuffer();
        buffer.writeVarInt(1);
        ItemMatchCodec.STREAM_CODEC.encode(buffer, WHEAT);
        buffer.writeVarInt(-1);

        // Act & Assert
        Assertions.assertThrows(DecoderException.class, () -> VillagerSupplyDemandSnapshotCodec.read(buffer));
    }

    @Test
    void write_offerListPastItsLimit_isRejected() {
        // Arrange
        List<VillagerSellableOffer> offers = new ArrayList<>();
        for (int i = 0; i <= VillagerGoodsLimits.MAX_OFFERS; i++) {
            offers.add(VillagerSellableOffer.builder().match(WHEAT).sellableNow(1).build());
        }
        VillagerSupplyDemandSnapshot snapshot = new VillagerSupplyDemandSnapshot(offers, List.of());

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> VillagerSupplyDemandSnapshotCodec.write(newBuffer(), snapshot));
    }

    @Test
    void write_needWithChoicesPastItsLimit_isRejected() {
        // Arrange
        List<ItemMatch> choices = new ArrayList<>();
        for (int i = 0; i <= VillagerGoodsLimits.MAX_NEED_CHOICES; i++) {
            choices.add(WHEAT);
        }
        VillagerSupplyDemandSnapshot snapshot = new VillagerSupplyDemandSnapshot(List.of(),
                List.of(VillagerNeed.builder().choices(choices).shortfall(1).build()));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> VillagerSupplyDemandSnapshotCodec.write(newBuffer(), snapshot));
    }

    /**
     * A buffer containing the counts for zero offers and one need, with no need data written yet.
     */
    private static FriendlyByteBuf bufferWithZeroOffersAndOneNeedCount() {
        FriendlyByteBuf buffer = newBuffer();
        buffer.writeVarInt(0);
        buffer.writeVarInt(1);
        return buffer;
    }

    private static FriendlyByteBuf newBuffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    private static VillagerSupplyDemandSnapshot roundtrip(VillagerSupplyDemandSnapshot snapshot) {
        FriendlyByteBuf buffer = newBuffer();
        VillagerSupplyDemandSnapshotCodec.write(buffer, snapshot);
        return VillagerSupplyDemandSnapshotCodec.read(buffer);
    }

}
