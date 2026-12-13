package dev.breezes.settlements.infrastructure.network.features.ui.sync.packet;

import dev.breezes.settlements.infrastructure.network.core.ServerBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * A request to open a UI session. Its request ID identifies this open in either reply.
 *
 * @param requestId a positive ID chosen by the client
 */
public record ServerBoundOpenUiPacket(UiChannel channel, long requestId, int villagerEntityId) implements ServerBoundPacket {

    public static final Type<ServerBoundOpenUiPacket> ID = new Type<>(ResourceLocationUtil.mod("ui_sync_open_serverbound"));
    public static final StreamCodec<FriendlyByteBuf, ServerBoundOpenUiPacket> CODEC =
            CustomPacketPayload.codec(ServerBoundOpenUiPacket::write, ServerBoundOpenUiPacket::decode);

    public ServerBoundOpenUiPacket {
        Validate.isTrue(requestId > 0, "requestId must be positive, got %d", requestId);
    }

    private static ServerBoundOpenUiPacket decode(@Nonnull FriendlyByteBuf buffer) {
        return new ServerBoundOpenUiPacket(UiChannelCodec.read(buffer), buffer.readLong(), buffer.readInt());
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        UiChannelCodec.write(buffer, this.channel);
        buffer.writeLong(this.requestId);
        buffer.writeInt(this.villagerEntityId);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
