package dev.breezes.settlements.infrastructure.network.features.ui.book.handler;

import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayRecordPacket;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;

@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundVillagerBookDayRecordPacketHandler
        implements ClientSidePacketHandler<ClientBoundVillagerBookDayRecordPacket> {

    private final VillagerBookSnapshotClientDispatcher dispatcher;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context, @Nonnull ClientBoundVillagerBookDayRecordPacket packet) {
        this.dispatcher.apply(packet.sessionId(), "book day record",
                bookState -> bookState.applyDayRecord(packet.snapshot()));
    }

}
