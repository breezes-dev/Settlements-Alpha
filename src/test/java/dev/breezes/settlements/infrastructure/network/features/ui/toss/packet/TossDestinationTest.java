package dev.breezes.settlements.infrastructure.network.features.ui.toss.packet;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TossDestinationTest {

    @Test
    void streamCodec_villagerHands_roundTrips() {
        TossDestination original = new TossDestination.VillagerHands(1234);

        assertEquals(original, roundTrip(original));
    }

    @Test
    void streamCodec_worldPoint_roundTrips() {
        TossDestination original = new TossDestination.WorldPoint(-12.5, 64.0625, 300.75);

        assertEquals(original, roundTrip(original));
    }

    @Test
    void streamCodec_entityCenter_roundTrips() {
        TossDestination original = new TossDestination.EntityCenter(5678);

        assertEquals(original, roundTrip(original));
    }

    private static TossDestination roundTrip(TossDestination destination) {
        ByteBuf buffer = Unpooled.buffer();
        TossDestination.STREAM_CODEC.encode(buffer, destination);
        return TossDestination.STREAM_CODEC.decode(buffer);
    }

}
