package dev.breezes.settlements.infrastructure.network.features.ui.sync.handler;

import dev.breezes.settlements.application.ui.sync.UiClientChannelDefinition;
import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.packet.ClientBoundOpenUiPacket;
import dev.breezes.settlements.presentation.ui.sync.UiClientState;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.CustomLog;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;
import java.util.Map;

@CustomLog
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundOpenUiPacketHandler implements ClientSidePacketHandler<ClientBoundOpenUiPacket> {

    private final UiClientState uiClientState;
    private final Map<UiChannel, UiClientChannelDefinition> channelDefinitions;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context, @Nonnull ClientBoundOpenUiPacket packet) {
        UiClientChannelDefinition definition = this.channelDefinitions.get(packet.channel());
        if (definition == null) {
            log.warn("Received open ack for unregistered ui channel {}", packet.channel());
            return;
        }
        if (!this.uiClientState.applyOpenAcknowledgment(packet.channel(), packet.requestId(), packet.sessionId(), packet.villagerEntityId())) {
            // The open was replaced or abandoned, so no screen wants this session
            this.uiClientState.closeSession(packet.channel(), packet.sessionId());
            return;
        }
        definition.getScreenOpener().openScreen(packet.sessionId(), packet.villagerEntityId());
    }

}
