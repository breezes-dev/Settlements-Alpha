package dev.breezes.settlements.application.settlement.membership;

import dev.breezes.settlements.application.settlement.founding.SettlementFoundingTicketService;
import dev.breezes.settlements.application.settlement.query.SettlementQueryService;
import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.settlement.model.Settlement;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Service acting on villagers' reports of where they live.
 * <p>
 * Must be called on the server thread.
 */
@ServerSide
@ServerScope
@RequiredArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class SettlementAssignmentService {

    private final SettlementQueryService settlementQueryService;
    private final SettlementMembershipService membershipService;
    private final SettlementFoundingTicketService foundingTicketService;

    /**
     * Handles a villager's report in its current dimension. A member can count at an unclaimed meeting bell without
     * filing a founding ticket. An unresolved membership is cleared, leaving assignment until the next report.
     * <p>
     * An unassigned villager joins the settlement claiming its meeting bell, or else the settlement claiming the
     * ground it stands on. If neither is claimed, it can file a founding ticket for its meeting bell.
     * Both kinds of bell report require a loaded bell in founder range and a dimension that allows founding.
     * A villager that can make neither has its previous report dropped.
     *
     * @param villager a villager in a server level
     * @throws IllegalStateException if the villager is not in a server level
     */
    public void handleReport(@Nonnull BaseVillager villager) {
        Validate.validState(villager.level() instanceof ServerLevel, "Villager %s is not in a server level", villager.getUUID());
        ServerLevel level = (ServerLevel) villager.level();

        // A villager that traveled may remember a bell in the dimension it left, which says nothing about this one
        Optional<BlockPos> bell = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT)
                .filter(meetingPoint -> meetingPoint.dimension().equals(level.dimension()))
                .map(GlobalPos::pos);

        if (villager.hasData(AttachmentRegistry.SETTLEMENT_MEMBERSHIP)) {
            this.membershipService.clearUnresolvableMembership(villager);
            this.reportAsMember(level, villager, bell.orElse(null));
            return;
        }

        Optional<Settlement> settlement = bell
                .flatMap(position -> this.settlementQueryService.getSettlementAt(level, position))
                .or(() -> this.settlementQueryService.getSettlementAt(level, villager.blockPosition()));
        if (settlement.isPresent()) {
            this.membershipService.join(level, settlement.get().id(), List.of(villager));
            // At once, or a founding ticket filed before joining would keep counting until the next report
            this.reportAsMember(level, villager, bell.orElse(null));
            return;
        }

        if (bell.isPresent()) {
            this.foundingTicketService.fileFoundingTicket(level, villager, bell.get());
        } else {
            this.foundingTicketService.withdrawReport(level, villager);
        }
    }

    /**
     * Counts the villager at its meeting bell if it is a member and no settlement claims the bell. Otherwise, drops its
     * last report.
     */
    private void reportAsMember(ServerLevel level, BaseVillager villager, @Nullable BlockPos bell) {
        // Empty when the membership was just cleared
        Optional<UUID> settlementId = villager.getExistingData(AttachmentRegistry.SETTLEMENT_MEMBERSHIP)
                .map(SettlementMembership::settlementId);
        if (settlementId.isEmpty()
                || bell == null
                || this.settlementQueryService.getSettlementAt(level, bell).isPresent()) {
            this.foundingTicketService.withdrawReport(level, villager);
            return;
        }

        // A member files no founding ticket, because it could not be a founder
        this.foundingTicketService.countMemberOfOtherSettlement(level, villager, bell, settlementId.get());
    }

}
