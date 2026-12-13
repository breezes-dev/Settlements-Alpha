package dev.breezes.settlements.infrastructure.network.features.ui.sync.handler;

import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ClientBoundUiOpenRefusedPacket;
import dev.breezes.settlements.presentation.ui.sync.UiClientState;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;

@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundUiOpenRefusedPacketHandler implements ClientSidePacketHandler<ClientBoundUiOpenRefusedPacket> {

    private final UiClientState uiClientState;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context, @Nonnull ClientBoundUiOpenRefusedPacket packet) {
        this.uiClientState.applyOpenRefusal(packet.channel(), packet.requestId(), packet.reasonKey());
    }

}
