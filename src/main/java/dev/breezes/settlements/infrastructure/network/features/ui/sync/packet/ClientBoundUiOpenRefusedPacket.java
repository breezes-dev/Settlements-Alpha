package dev.breezes.settlements.infrastructure.network.features.ui.sync.packet;

import dev.breezes.settlements.infrastructure.network.core.ClientBoundPacket;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * The server's refusal of an open request, sent when it started no session.
 *
 * @param requestId the positive ID of the refused open request
 */
public record ClientBoundUiOpenRefusedPacket(UiChannel channel,
                                             long requestId,
                                             String reasonKey) implements ClientBoundPacket {

    private static final int MAX_REASON_KEY_LENGTH = 256;

    public static final Type<ClientBoundUiOpenRefusedPacket> ID = new Type<>(ResourceLocationUtil.mod("ui_sync_open_refused_clientbound"));
    public static final StreamCodec<FriendlyByteBuf, ClientBoundUiOpenRefusedPacket> CODEC =
            CustomPacketPayload.codec(ClientBoundUiOpenRefusedPacket::write, ClientBoundUiOpenRefusedPacket::decode);

    public ClientBoundUiOpenRefusedPacket {
        Validate.isTrue(requestId > 0, "requestId must be positive, got %d", requestId);
        Validate.notBlank(reasonKey, "reasonKey must not be blank");
    }

    private static ClientBoundUiOpenRefusedPacket decode(@Nonnull FriendlyByteBuf buffer) {
        return new ClientBoundUiOpenRefusedPacket(UiChannelCodec.read(buffer), buffer.readLong(), buffer.readUtf(MAX_REASON_KEY_LENGTH));
    }

    private void write(@Nonnull FriendlyByteBuf buffer) {
        UiChannelCodec.write(buffer, this.channel);
        buffer.writeLong(this.requestId);
        buffer.writeUtf(this.reasonKey, MAX_REASON_KEY_LENGTH);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

}
