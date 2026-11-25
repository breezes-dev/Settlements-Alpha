package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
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
 * Situational rule that picks up nearby items when the villager perceived demanded items on the ground and has free
 * time.
 */
@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class CollectDemandedItemSituationalRule implements CodeOwnedSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(3);

    private static final Set<Activity> IDLE_WINDOW_ACTIVITIES = Set.of(Activity.WORK, Activity.MEET, Activity.IDLE);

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
        return SituationalCadence.NONE;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity != null && IDLE_WINDOW_ACTIVITIES.contains(activity);
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        if (villager.getSettlementsBrain().getMemory(MemoryTypeRegistry.DEMANDED_GROUND_ITEMS).isEmpty()) {
            return null;
        }

        return new SituationalRequest.CatalogBehavior(BehaviorKey.COLLECT_DEMANDED_ITEM);
    }

}
