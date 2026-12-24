package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.trading.TradeSessionRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Situational rule that fires when another villager has sent this villager a trade invite.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class TradeAcceptSituationalRule implements CodeOwnedSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(1);

    private final TradeSessionRegistry tradeSessionRegistry;

    @Override
    public SituationalTier tier() {
        return SituationalTier.REACTIVE;
    }

    @Override
    public SituationalAdmissionMode admissionMode() {
        return SituationalAdmissionMode.MAY_INTERRUPT;
    }

    @Override
    public ClockTicks probeInterval() {
        return PROBE_INTERVAL;
    }

    @Override
    public SituationalCadence cadence() {
        return SituationalCadence.NONE;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity != Activity.REST;
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        if (!this.tradeSessionRegistry.hasInviteFor(villager.getUUID())) {
            return null;
        }
        return new SituationalRequest.CatalogBehavior(BehaviorKey.TRADE_ACCEPT);
    }

}
