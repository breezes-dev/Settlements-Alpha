package dev.breezes.settlements.infrastructure.network.features.ui.book.handler;

import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookLiveFactsPacket;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;

@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundVillagerBookLiveFactsPacketHandler implements ClientSidePacketHandler<ClientBoundVillagerBookLiveFactsPacket> {

    private final VillagerBookSnapshotClientDispatcher dispatcher;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context, @Nonnull ClientBoundVillagerBookLiveFactsPacket packet) {
        this.dispatcher.apply(packet.sessionId(), "book live facts",
                bookState -> bookState.applyLiveFacts(packet.snapshot()));
    }

}
