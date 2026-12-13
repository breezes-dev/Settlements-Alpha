package dev.breezes.settlements.infrastructure.network.features.ui.book.handler;

import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookSupplyDemandPacket;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;

@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundVillagerBookSupplyDemandPacketHandler
        implements ClientSidePacketHandler<ClientBoundVillagerBookSupplyDemandPacket> {

    private final VillagerBookSnapshotClientDispatcher dispatcher;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context,
                            @Nonnull ClientBoundVillagerBookSupplyDemandPacket packet) {
        this.dispatcher.apply(packet.sessionId(), "book supply and demand",
                bookState -> bookState.applySupplyDemand(packet.snapshot()));
    }

}
