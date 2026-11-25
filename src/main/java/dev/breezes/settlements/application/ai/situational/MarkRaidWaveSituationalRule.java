package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.brain.ActivityArbiter;
import dev.breezes.settlements.application.ai.raid.RaidWaveMarkRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.mixins.RaidMixin;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Requests a qualified cartographer's sighting of an unmarked pre-wave window.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class MarkRaidWaveSituationalRule implements CodeOwnedSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(2);

    private final RaidWaveMarkRegistry marks;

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
        return SituationalCadence.NONE;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity == Activity.PRE_RAID;
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        if (!VillagerProfessionKey.CARTOGRAPHER.equals(villager.getProfession())
                || villager.getExpertise().getLevel() < Expertise.JOURNEYMAN.getLevel()) {
            return null;
        }

        Raid raid = level.getRaidAt(villager.blockPosition());
        if (!ActivityArbiter.isRaidAwaitingWave(raid)
                || ((RaidMixin) raid).getRaidWaveSpawnPos().isEmpty()
                || !this.marks.isAvailable(raid, villager.getUUID())) {
            return null;
        }

        // Evaluation can lose arbitration, so only the behavior's start may claim this window.
        return new SituationalRequest.CatalogBehavior(BehaviorKey.MARK_RAID_WAVE);
    }

}
