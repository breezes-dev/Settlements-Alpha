package dev.breezes.settlements.infrastructure.network.features.ui.book.handler;

import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookBelongingsPacket;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;

@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundVillagerBookBelongingsPacketHandler
        implements ClientSidePacketHandler<ClientBoundVillagerBookBelongingsPacket> {

    private final VillagerBookSnapshotClientDispatcher dispatcher;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context, @Nonnull ClientBoundVillagerBookBelongingsPacket packet) {
        this.dispatcher.apply(packet.sessionId(), "book belongings",
                bookState -> bookState.applyBelongings(packet.snapshot()));
    }

}
