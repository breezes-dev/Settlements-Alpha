package dev.breezes.settlements.infrastructure.network.features.ui.book.codec;

import dev.breezes.settlements.application.ui.book.VillagerHungerCategory;
import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.domain.personality.OriginType;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class VillagerLiveFactsSnapshotCodecTest {

    @Test
    void roundtrip_everyOptionalFieldPresent_preservesSnapshot() {
        VillagerLiveFactsSnapshot input = baseSnapshot()
                .bedPos(new BlockPos(100, 64, -200))
                .jobSitePos(new BlockPos(105, 65, -195))
                .bellPos(new BlockPos(-3, 70, 12))
                .build();

        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_everyOptionalFieldAbsent_preservesSnapshot() {
        VillagerLiveFactsSnapshot input = baseSnapshot()
                .bedPos(null)
                .jobSitePos(null)
                .bellPos(null)
                .build();

        Assertions.assertEquals(input, roundtrip(input));
    }

    @Test
    void roundtrip_eachHungerCategory_preservesCategory() {
        for (VillagerHungerCategory category : VillagerHungerCategory.values()) {
            VillagerLiveFactsSnapshot input = baseSnapshot().hungerCategory(category).build();

            Assertions.assertEquals(category, roundtrip(input).hungerCategory());
        }
    }

    @Test
    void roundtrip_eachOrigin_preservesOrigin() {
        for (OriginType origin : OriginType.values()) {
            VillagerLiveFactsSnapshot input = baseSnapshot().origin(origin).build();

            Assertions.assertEquals(origin, roundtrip(input).origin());
        }
    }

    @Test
    void construction_hungerPercentAboveHundred_isRejected() {
        VillagerLiveFactsSnapshot.VillagerLiveFactsSnapshotBuilder builder = baseSnapshot()
                .hungerPercent(101);

        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    private static VillagerLiveFactsSnapshot roundtrip(VillagerLiveFactsSnapshot snapshot) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        VillagerLiveFactsSnapshotCodec.write(buffer, snapshot);
        return VillagerLiveFactsSnapshotCodec.read(buffer);
    }

    private static VillagerLiveFactsSnapshot.VillagerLiveFactsSnapshotBuilder baseSnapshot() {
        return VillagerLiveFactsSnapshot.builder()
                .origin(OriginType.WORLDGEN)
                .hungerCategory(VillagerHungerCategory.HUNGRY)
                .hungerPercent(64)
                .reputation(-7)
                .tradeExperience(42);
    }

}
