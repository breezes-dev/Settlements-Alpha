package dev.breezes.settlements.infrastructure.network.features.ui.sync.packet;

import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.Builder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * The server's acknowledgment that it started a session for an open request.
 *
 * @param requestId the positive ID of the open request this acknowledges
 * @param sessionId the positive ID of the started session
 */
@Builder
public record ClientBoundOpenUiPacket(UiChannel channel,
                                      long requestId,
                                      long sessionId,
                                      int villagerEntityId) implements ClientBoundPacket {

    public static final Type<ClientBoundOpenUiPacket> ID = new Type<>(ResourceLocationUtil.mod("ui_sync_open_clientbound"));
    public static final StreamCodec<FriendlyByteBuf, ClientBoundOpenUiPacket> CODEC =
            CustomPacketPayload.codec(ClientBoundOpenUiPacket::write, ClientBoundOpenUiPacket::decode);

    public ClientBoundOpenUiPacket {
        Validate.isTrue(requestId > 0, "requestId must be positive, got %d", requestId);
        Validate.isTrue(sessionId > 0, "sessionId must be positive, got %d", sessionId);
    }

    private static ClientBoundOpenUiPacket decode(@Nonnull FriendlyByteBuf buffer) {
        return builder()
                .channel(UiChannelCodec.read(buffer))
                .requestId(buffer.readLong())
                .sessionId(buffer.readLong())
                .villagerEntityId(buffer.readInt())
                .build();
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        UiChannelCodec.write(buffer, this.channel);
        buffer.writeLong(this.requestId);
        buffer.writeLong(this.sessionId);
        buffer.writeInt(this.villagerEntityId);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
