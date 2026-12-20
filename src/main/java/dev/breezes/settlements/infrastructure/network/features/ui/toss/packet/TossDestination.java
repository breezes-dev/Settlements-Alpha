package dev.breezes.settlements.infrastructure.network.features.ui.toss.packet;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;

import javax.annotation.Nonnull;

/**
 * Where a visual item toss ends.
 */
public sealed interface TossDestination {

    StreamCodec<ByteBuf, TossDestination> STREAM_CODEC = StreamCodec.of(
            TossDestination::write,
            TossDestination::read);

    /**
     * The hands of the villager with the given entity id; the toss is caught there.
     */
    record VillagerHands(int entityId) implements TossDestination {
    }

    /**
     * A fixed point in world coordinates; the toss ends there.
     */
    record WorldPoint(double x, double y, double z) implements TossDestination {
    }

    /**
     * The bounding-box center of the entity with the given entity id; the toss ends there, tracked as the entity
     * moves.
     */
    record EntityCenter(int entityId) implements TossDestination {
    }

    // Tag 0 is villager hands, tag 1 is a world point, and tag 2 is an entity center; the tags are the wire format
    private static void write(@Nonnull ByteBuf buffer, @Nonnull TossDestination destination) {
        switch (destination) {
            case VillagerHands hands -> {
                VarInt.write(buffer, 0);
                VarInt.write(buffer, hands.entityId());
            }
            case WorldPoint point -> {
                VarInt.write(buffer, 1);
                buffer.writeDouble(point.x());
                buffer.writeDouble(point.y());
                buffer.writeDouble(point.z());
            }
            case EntityCenter center -> {
                VarInt.write(buffer, 2);
                VarInt.write(buffer, center.entityId());
            }
        }
    }

    private static TossDestination read(@Nonnull ByteBuf buffer) {
        int tag = VarInt.read(buffer);
        return switch (tag) {
            case 0 -> new VillagerHands(VarInt.read(buffer));
            case 1 -> new WorldPoint(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
            case 2 -> new EntityCenter(VarInt.read(buffer));
            default -> throw new IllegalArgumentException("Unknown toss destination tag: " + tag);
        };
    }

}
