package dev.breezes.settlements.infrastructure.network.features.ui.toss.packet;

import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * Client-bound request for a visual item toss from a villager to a destination.
 *
 * @param stack       a non-empty stack copied on construction; callers must not modify the stored copy
 * @param flightTicks duration from launch to arrival in client ticks; must be at least 1
 */
public record ClientBoundItemTossPacket(int giverEntityId,
                                        TossDestination destination,
                                        ItemStack stack,
                                        int flightTicks) implements ClientBoundPacket {

    public static final Type<ClientBoundItemTossPacket> ID = new Type<>(ResourceLocationUtil.mod("packet_item_toss_clientbound"));
    public static final StreamCodec<FriendlyByteBuf, ClientBoundItemTossPacket> CODEC =
            CustomPacketPayload.codec(ClientBoundItemTossPacket::write, ClientBoundItemTossPacket::decode);

    /**
     * @throws IllegalArgumentException if stack is empty or flightTicks is less than 1
     */
    public ClientBoundItemTossPacket {
        Validate.isTrue(flightTicks >= 1, "flightTicks must be at least 1: %s", flightTicks);
        Validate.isTrue(!stack.isEmpty(), "stack must not be empty");
        stack = stack.copy();
    }

    /**
     * A toss that the receiving villager catches in their hands.
     */
    public static ClientBoundItemTossPacket villagerToVillager(@Nonnull BaseVillager giver,
                                                               @Nonnull BaseVillager receiver,
                                                               @Nonnull ItemStack stack,
                                                               int flightTicks) {
        return new ClientBoundItemTossPacket(giver.getId(), new TossDestination.VillagerHands(receiver.getId()), stack,
                flightTicks);
    }

    /**
     * A toss that ends at a fixed world point, where the item vanishes on arrival.
     */
    public static ClientBoundItemTossPacket villagerToWorldPoint(@Nonnull BaseVillager giver,
                                                                 @Nonnull Vec3 point,
                                                                 @Nonnull ItemStack stack,
                                                                 int flightTicks) {
        return new ClientBoundItemTossPacket(giver.getId(), new TossDestination.WorldPoint(point.x, point.y, point.z),
                stack, flightTicks);
    }

    /**
     * A toss that homes onto the center of the target entity, where the item vanishes on arrival.
     */
    public static ClientBoundItemTossPacket villagerToEntityCenter(@Nonnull BaseVillager giver,
                                                                   @Nonnull Entity target,
                                                                   @Nonnull ItemStack stack,
                                                                   int flightTicks) {
        return new ClientBoundItemTossPacket(giver.getId(), new TossDestination.EntityCenter(target.getId()), stack,
                flightTicks);
    }

    private static ClientBoundItemTossPacket decode(@Nonnull FriendlyByteBuf buffer) {
        int giverEntityId = buffer.readVarInt();
        TossDestination destination = TossDestination.STREAM_CODEC.decode(buffer);
        // Play payloads always arrive in a registry-aware buffer, which an item's components need to decode
        ItemStack stack = ItemStack.STREAM_CODEC.decode((RegistryFriendlyByteBuf) buffer);
        int flightTicks = buffer.readVarInt();
        return new ClientBoundItemTossPacket(giverEntityId, destination, stack, flightTicks);
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.giverEntityId);
        TossDestination.STREAM_CODEC.encode(buffer, this.destination);
        ItemStack.STREAM_CODEC.encode((RegistryFriendlyByteBuf) buffer, this.stack);
        buffer.writeVarInt(this.flightTicks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
