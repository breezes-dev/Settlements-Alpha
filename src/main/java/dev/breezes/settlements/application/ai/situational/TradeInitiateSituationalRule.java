package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.brain.IBrain;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Set;

/**
 * Situational rule that opens a trade when the villager perceived a seller of a wanted item and has free time.
 */
@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class TradeInitiateSituationalRule implements CodeOwnedSituationalRule {

    private static final Set<Activity> IDLE_WINDOW_ACTIVITIES = Set.of(Activity.WORK, Activity.MEET, Activity.IDLE);

    // The trigger only reads the seller memory; the sensor that fills it does the costly scan.
    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(1);

    // A trade that fell through leaves the seller and the want in place, so the seller alone would re-invite at once
    private static final SituationalCadence CADENCE = SituationalCadence.spacedFromRunEnd(
            BehaviorKey.TRADE_INITIATE, ClockTicksRange.of(ClockTicks.seconds(10)));

    @Override
    public SituationalTier tier() {
        return SituationalTier.OPPORTUNISTIC;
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
        return CADENCE;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity != null && IDLE_WINDOW_ACTIVITIES.contains(activity);
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        IBrain brain = villager.getSettlementsBrain();
        if (brain.getMemory(MemoryTypeRegistry.DEMANDED_ITEM_SELLER).isEmpty()) {
            return null;
        }

        return new SituationalRequest.CatalogBehavior(BehaviorKey.TRADE_INITIATE);
    }

}
