package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.RepairIronGolemConfig;
import dev.breezes.settlements.application.ai.brain.ActivityArbiter;
import dev.breezes.settlements.application.economy.demand.DemandSignalService;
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
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Situational rule that sends a villager able to repair golems to a damaged iron golem it senses while a raid waits
 * for its next wave.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class RepairIronGolemPreRaidSituationalRule implements CodeOwnedSituationalRule {

    // Short because the pre-wave window is brief and the smith still has to walk to the golem
    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(2);

    private final RepairIronGolemConfig config;
    private final DemandSignalService demandSignals;

    @Override
    public SituationalTier tier() {
        return SituationalTier.DUTY;
    }

    @Override
    public SituationalAdmissionMode admissionMode() {
        return SituationalAdmissionMode.WHEN_FREE;
    }

    @Override
    public ClockTicks probeInterval() {
        return PROBE_INTERVAL;
    }

    @Override
    public SituationalCadence cadence() {
        return RepairIronGolemOpportunity.CADENCE;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity == Activity.PRE_RAID;
    }

    @Override
    @Nullable
    public SituationalRequest.CatalogBehavior evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        if (!ActivityArbiter.isRaidAwaitingWave(level.getRaidAt(villager.blockPosition()))) {
            return null;
        }

        IronGolem golem = RepairIronGolemOpportunity.findGolemToRepair(villager, this.config, this.demandSignals);
        if (golem == null) {
            return null;
        }

        return new SituationalRequest.CatalogBehavior(BehaviorKey.REPAIR_IRON_GOLEM, golem);
    }

}
