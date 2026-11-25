package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.hunger.EatFoodBehavior;
import dev.breezes.settlements.application.hunger.HungerConfig;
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
 * Required meal rule for a critically hungry villager with food available.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class CriticalHungerSituationalRule implements CodeOwnedSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(2);
    private static final float CRITICAL_HUNGER_MARGIN = 0.1f;

    private final HungerConfig hungerConfig;

    @Override
    public SituationalTier tier() {
        return SituationalTier.OPPORTUNISTIC;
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
        // A meal may leave hunger critical, so the next probe can request another.
        return SituationalCadence.NONE;
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity == Activity.WORK || activity == Activity.MEET || activity == Activity.IDLE;
    }

    @Override
    @Nullable
    public SituationalRequest evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        float criticalLine = criticalHungerLine(this.hungerConfig.effectStartThreshold(), this.hungerConfig.eatPriorityThreshold());
        if (villager.getHunger() < criticalLine
                && EatFoodBehavior.selectMeal(villager.getSettlementsInventory()).isPresent()) {
            return new SituationalRequest.CatalogBehavior(BehaviorKey.EAT_FOOD);
        }
        return null;
    }

    /**
     * Returns the exclusive hunger limit for a critical meal.
     */
    static float criticalHungerLine(float effectStartThreshold, float eatPriorityThreshold) {
        // Cap the line so even a full-health villager is hungry enough to eat.
        return Math.min(effectStartThreshold + CRITICAL_HUNGER_MARGIN, eatPriorityThreshold);
    }

}
