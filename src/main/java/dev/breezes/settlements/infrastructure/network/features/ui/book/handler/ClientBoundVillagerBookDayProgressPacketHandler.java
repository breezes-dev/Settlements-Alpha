package dev.breezes.settlements.infrastructure.network.features.ui.book.handler;

import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayProgressPacket;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;

@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundVillagerBookDayProgressPacketHandler
        implements ClientSidePacketHandler<ClientBoundVillagerBookDayProgressPacket> {

    private final VillagerBookSnapshotClientDispatcher dispatcher;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context,
                            @Nonnull ClientBoundVillagerBookDayProgressPacket packet) {
        this.dispatcher.apply(packet.sessionId(), "book day progress",
                bookState -> bookState.applyDayProgress(packet.snapshot()));
    }

}
