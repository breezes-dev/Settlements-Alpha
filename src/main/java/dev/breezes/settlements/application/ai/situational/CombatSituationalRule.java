package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.bootstrap.registry.activities.ActivityRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.ai.threat.ThreatVerdict;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Situational rule that hands a villager whose threat verdict is COMBAT to a {@link CombatForegroundAction}.
 */
@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class CombatSituationalRule implements CodeOwnedSituationalRule {

    // Short because a villager whose verdict is COMBAT stands idle until its fight starts
    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(0.5);

    /**
     * Longest one fight run lasts. A fight that is still warranted afterwards starts again at the rule's next probe.
     */
    private static final ClockTicks RUN_CEILING = ClockTicks.minutes(2);

    @Override
    public SituationalTier tier() {
        return SituationalTier.EMERGENCY;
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
        return activity == ActivityRegistry.COMBAT;
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        if (villager.getSettlementsBrain().threats().verdict() != ThreatVerdict.COMBAT) {
            return null;
        }

        return new SituationalRequest.PreparedAction(new CombatForegroundAction(villager), RUN_CEILING);
    }

}
