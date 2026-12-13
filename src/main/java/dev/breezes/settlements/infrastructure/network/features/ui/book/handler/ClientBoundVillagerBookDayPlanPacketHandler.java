package dev.breezes.settlements.infrastructure.network.features.ui.book.handler;

import dev.breezes.settlements.infrastructure.network.core.ClientSidePacketHandler;
import dev.breezes.settlements.infrastructure.network.features.ui.book.packet.ClientBoundVillagerBookDayPlanPacket;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nonnull;

@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public class ClientBoundVillagerBookDayPlanPacketHandler
        implements ClientSidePacketHandler<ClientBoundVillagerBookDayPlanPacket> {

    private final VillagerBookSnapshotClientDispatcher dispatcher;

    @Override
    public void runOnClient(@Nonnull IPayloadContext context, @Nonnull ClientBoundVillagerBookDayPlanPacket packet) {
        this.dispatcher.apply(packet.sessionId(), "book day plan",
                bookState -> bookState.applyDayPlan(packet.snapshot()));
    }

}
