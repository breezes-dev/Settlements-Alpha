package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.librarian.BindVexesConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.librarian.VexBinding;
import dev.breezes.settlements.application.ai.brain.ActivityArbiter;
import dev.breezes.settlements.bootstrap.registry.activities.ActivityRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.perception.PerceivedEntities;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Situational rule that sends a librarian sheltering from a raid wave to bind the unbound vexes it senses.
 */
@ServerScope
public final class BindVexesSituationalRule implements CodeOwnedSituationalRule {

    // Short because vexes live briefly and the trigger is cheap
    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(2);

    /**
     * The wait after a cast that bound nothing, should be lower than at the cooldown for successful binds.
     */
    private static final ClockTicks EMPTY_CAST_RETRY = ClockTicks.seconds(5);

    private final SituationalCadence cadence;

    @Inject
    BindVexesSituationalRule(@Nonnull BindVexesConfig config) {
        ClockTicks spacing = config.cadence();
        ClockTicks emptyCastRetry = ClockTicks.of(Math.min(EMPTY_CAST_RETRY.getTicks(), spacing.getTicks()));
        this.cadence = SituationalCadence.spacedFromEffect(BehaviorKey.BIND_VEXES, ClockTicksRange.of(spacing))
                .withFailedAttemptThrottle(ClockTicksRange.of(emptyCastRetry));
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
        // Binding serves only a live wave
        return activity == ActivityRegistry.RAID_HIDE;
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        // Rules apply to every villager, so a librarian's own is scoped here
        if (!VillagerProfessionKey.LIBRARIAN.equals(villager.getProfession())) {
            return null;
        }

        if (!ActivityArbiter.isRaidWaveLive(level.getRaidAt(villager.blockPosition()))) {
            return null;
        }

        // A channel with nothing to bind would play for nothing
        boolean anyBindable = villager.getSettlementsBrain().getMemory(MemoryTypeRegistry.NEARBY_HOSTILES)
                .orElse(PerceivedEntities.empty())
                .ofType(LivingEntity.class, hostile -> VexBinding.isBindable(hostile, level))
                .findAny()
                .isPresent();
        if (!anyBindable) {
            return null;
        }

        return new SituationalRequest.CatalogBehavior(BehaviorKey.BIND_VEXES);
    }

}
