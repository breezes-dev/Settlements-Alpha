package dev.breezes.settlements.application.settlement.founding;

import dev.breezes.settlements.application.settlement.founding.SettlementFoundingOutcome.Founded;
import dev.breezes.settlements.application.settlement.founding.SettlementFoundingOutcome.Reason;
import dev.breezes.settlements.application.settlement.founding.SettlementFoundingOutcome.Refused;
import dev.breezes.settlements.application.settlement.query.SettlementQueryService;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.generation.model.geometry.BlockPosition;
import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingTally;
import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingTally.FoundingRefusalAction;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.worldgen.BlockPositionConverter;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Server-thread service for automatic founding and progress at unclaimed bells.
 * Founding tickets determine when to attempt a founding, never who the founders are.
 */
@ServerSide
@ServerScope
@CustomLog(topic = "settlement")
@RequiredArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class SettlementFoundingTicketService {

    private final SettlementFoundingService foundingService;
    private final SettlementQueryService settlementQueryService;
    private final SettlementFoundingConfig config;
    private final SettlementFoundingStatusSync statusSync;

    /**
     * One tally per reporting level. An empty tally stays until the next sweep can clear its bell statuses.
     */
    private final Map<ServerLevel, SettlementFoundingTally> talliesByLevel = new IdentityHashMap<>();

    /**
     * Files a founding ticket for the bell, replacing the villager's last report in the level. Files none, and drops
     * the last report, if founding is disabled in the dimension, the villager is out of range, or the bell is missing
     * or unloaded.
     *
     * @param level    the villager's level, which the bell must be in
     * @param villager a villager that belongs to no settlement
     * @param bell     the bell the villager has as its meeting point, on land no settlement claims
     */
    public void fileFoundingTicket(@Nonnull ServerLevel level, @Nonnull BaseVillager villager, @Nonnull BlockPos bell) {
        if (!canBeCountedAt(level, villager, bell)) {
            this.withdrawReport(level, villager);
            return;
        }

        this.tallyOf(level).fileFoundingTicket(villager.getUUID(), BlockPositionConverter.fromMinecraft(bell),
                level.getGameTime());
    }

    /**
     * Counts a member of a settlement at an unclaimed bell, replacing its last report in the level. The member never
     * brings the bell closer to a founding. It is not counted, and its last report is dropped, when the dimension
     * excludes foundings, it is out of range, or no bell stands at the position in a loaded chunk.
     *
     * @param level        the villager's level, which the bell must be in
     * @param villager     a villager that belongs to the settlement
     * @param bell         the bell the villager has as its meeting point, on land no settlement claims
     * @param settlementId the settlement the villager belongs to
     */
    public void countMemberOfOtherSettlement(@Nonnull ServerLevel level,
                                             @Nonnull BaseVillager villager,
                                             @Nonnull BlockPos bell,
                                             @Nonnull UUID settlementId) {
        if (!canBeCountedAt(level, villager, bell)) {
            this.withdrawReport(level, villager);
            return;
        }

        this.tallyOf(level).countMemberOfOtherSettlement(villager.getUUID(), BlockPositionConverter.fromMinecraft(bell),
                settlementId, level.getGameTime());
    }

    /**
     * Drops the villager's report in the level, if it has one.
     */
    public void withdrawReport(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        SettlementFoundingTally tally = this.talliesByLevel.get(level);
        if (tally != null) {
            tally.withdrawReport(villager.getUUID());
        }
    }

    /**
     * Processes founding tickets: Removes expired reports and claimed bells, attempts due foundings, and publishes
     * the resulting bell statuses.
     */
    public void tick(@Nonnull ServerLevel level) {
        SettlementFoundingTally tally = this.talliesByLevel.get(level);
        long gameTime = level.getGameTime();
        // A frozen game time can rest on a whole second, which would repeat the sweep on every tick of the freeze
        if (tally == null
                || !level.tickRateManager().runsNormally()
                || gameTime % ClockTicks.TICKS_PER_SECOND != 0) {
            return;
        }

        for (BlockPosition bell : tally.bellsWithReports()) {
            BlockPos bellBlock = BlockPositionConverter.toMinecraft(bell);
            if (this.settlementQueryService.getSettlementAt(level, bellBlock).isPresent()) {
                tally.dropBell(bell);
            }
        }

        List<BlockPosition> dueBells = tally.refreshDueBells(gameTime,
                bell -> SettlementFounderArea.isReady(level, BlockPositionConverter.toMinecraft(bell)));
        // The due bells are a copy, so a founding refused on the spot can change the tally during this loop
        for (BlockPosition bell : dueBells) {
            this.startFounding(level, tally, bell);
        }

        // After the foundings, so a bell refused on the spot never shows as being founded in between
        this.statusSync.show(level, tally.statusesByBell());
        // Removing the last report must also clear any status still visible on the bell
        if (tally.isEmpty()) {
            this.talliesByLevel.remove(level);
        }
    }

    /**
     * Discards the level's reports and cached bell statuses. A pending founding cannot recreate the discarded tally.
     */
    public void forgetLevel(@Nonnull ServerLevel level) {
        this.talliesByLevel.remove(level);
        this.statusSync.forgetLevel(level);
    }

    private SettlementFoundingTally tallyOf(ServerLevel level) {
        return this.talliesByLevel.computeIfAbsent(level,
                ignored -> new SettlementFoundingTally(this.config.minimumResidents()));
    }

    private static boolean canBeCountedAt(ServerLevel level, BaseVillager villager, BlockPos bell) {
        // A villager can still remember a broken bell until it gets close enough to check it at meeting time
        return SettlementFounderArea.contains(bell, villager.position())
                && SettlementFoundingService.dimensionAllowsFounding(level)
                && SettlementFoundingService.bellRefusal(level, bell).isEmpty();
    }

    private void startFounding(ServerLevel level, SettlementFoundingTally tally, BlockPosition bell) {
        BlockPos bellBlock = BlockPositionConverter.toMinecraft(bell);
        CompletableFuture<SettlementFoundingOutcome> founding;
        try {
            founding = this.foundingService.found(level, bellBlock, this.config.minimumResidents());
        } catch (RuntimeException exception) {
            // An uncaught exception here could crash the level tick again after every server restart
            log.error("Starting a founding at {} in {} failed", bellBlock, level.dimension().location(), exception);
            founding = CompletableFuture.failedFuture(exception);
        }
        // An immediate refusal must not briefly replace the previous reason with a progress message
        if (!founding.isDone()) {
            tally.clearRefusalForStartedFounding(bell);
        }
        founding.whenComplete((outcome, failure) -> this.applyOutcome(level, bell, outcome, failure));
    }

    private void applyOutcome(ServerLevel level,
                              BlockPosition bell,
                              @Nullable SettlementFoundingOutcome outcome,
                              @Nullable Throwable failure) {
        // The level can be forgotten during the survey, and its reports must not come back
        SettlementFoundingTally tally = this.talliesByLevel.get(level);
        if (tally == null) {
            return;
        }

        if (failure != null) {
            tally.applyRefusal(bell, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE, level.getGameTime());
            return;
        }

        switch (outcome) {
            case Founded founded -> tally.dropBell(bell);
            case Refused refused -> tally.applyRefusal(bell, refusalActionFor(refused.reason()), level.getGameTime());
        }
    }

    /**
     * Returns how an automatic founding refused for the reason affects the bell's next attempt.
     */
    static FoundingRefusalAction refusalActionFor(@Nonnull Reason reason) {
        // A switch expression, because a statement over an enum compiles even when it misses a constant
        return switch (reason) {
            case TOO_FEW_CHUNKS -> FoundingRefusalAction.RETRY_LATER_SHORT_OF_LAND;
            case UNNAMED, NOT_STORED -> FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE;
            case BELL_UNLOADED, AREA_NOT_READY, TOO_FEW_FOUNDERS -> FoundingRefusalAction.WAIT_AGAIN;
            // A pending attempt can still succeed, so this refusal adds no retry delay
            case IN_FLIGHT -> FoundingRefusalAction.STAY_DUE;
            case DIMENSION_EXCLUDED, NO_BELL, CLAIMED -> FoundingRefusalAction.DROP;
        };
    }

}
