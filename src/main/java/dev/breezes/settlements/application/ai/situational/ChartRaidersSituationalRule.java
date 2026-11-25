package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.ChartRaidersConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.RaidCharting;
import dev.breezes.settlements.bootstrap.registry.activities.ActivityRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Situational rule that sends a cartographer sheltering from a raid wave to chart the raiders nobody has charted yet.
 */
@ServerScope
public final class ChartRaidersSituationalRule implements CodeOwnedSituationalRule {

    // Short because the trigger is cheap and charting is a raid duty
    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(2);

    /**
     * The wait after a pulse that charted nobody.
     */
    private static final ClockTicks EMPTY_PULSE_RETRY = ClockTicks.seconds(15);

    private final SituationalCadence cadence;

    @Inject
    ChartRaidersSituationalRule(@Nonnull ChartRaidersConfig config) {
        ClockTicks spacing = config.cadence();
        ClockTicks emptyPulseRetry = ClockTicks.of(Math.min(EMPTY_PULSE_RETRY.getTicks(), spacing.getTicks()));
        this.cadence = SituationalCadence.spacedFromEffect(BehaviorKey.CHART_RAIDERS, ClockTicksRange.of(spacing))
                .withFailedAttemptThrottle(ClockTicksRange.of(emptyPulseRetry));
    }

    @Override
    public SituationalTier tier() {
        return SituationalTier.DUTY;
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
        return this.cadence;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        // Charting serves only a live wave
        return activity == ActivityRegistry.RAID_HIDE;
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        // Rules apply to every villager, so a cartographer's own is scoped here
        if (!VillagerProfessionKey.CARTOGRAPHER.equals(villager.getProfession())) {
            return null;
        }

        Optional<Raid> raid = RaidCharting.raidInWave(level, villager);
        if (raid.isEmpty()) {
            return null;
        }

        // A sketch with nobody to chart would play for nothing
        boolean anyChartable = raid.get().getAllRaiders().stream()
                .anyMatch(raider -> RaidCharting.isChartable(raider, level));
        if (!anyChartable) {
            return null;
        }

        return new SituationalRequest.CatalogBehavior(BehaviorKey.CHART_RAIDERS);
    }

}
