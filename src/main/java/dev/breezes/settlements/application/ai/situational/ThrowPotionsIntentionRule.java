package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.HealingScanner;
import dev.breezes.settlements.application.ai.execution.InteractionCategory;
import dev.breezes.settlements.application.ai.execution.InteractionTargetClaims;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.perception.PerceivedEntities;
import dev.breezes.settlements.domain.ai.perception.SensedEntity;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.TargetTypeFilter;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Lets a healer act on an adopted intention to throw a potion at the most hurt unclaimed friendly it senses and can
 * supply an allowed potion for, interrupting planned work during free-time activities.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class ThrowPotionsIntentionRule implements IntentionSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(2);
    // Long enough for a thrown splash to land before the rule looks for the next hurt friendly.
    private static final ClockTicksRange SPACING_FROM_EFFECT = ClockTicksRange.between(ClockTicks.seconds(3), ClockTicks.seconds(4));
    private static final ClockTicksRange FAILED_ATTEMPT_THROTTLE = ClockTicksRange.between(ClockTicks.seconds(10), ClockTicks.seconds(20));

    private static final SituationalCadence CADENCE = SituationalCadence.spacedFromEffect(BehaviorKey.THROW_POTIONS, SPACING_FROM_EFFECT)
            .withFailedAttemptThrottle(FAILED_ATTEMPT_THROTTLE);

    private final HealingScanner scanner;
    private final InteractionTargetClaims targetClaims;

    @Override
    public BehaviorKey behaviorKey() {
        return BehaviorKey.THROW_POTIONS;
    }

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
        return CADENCE;
    }

    @Override
    public Optional<InteractionCategory> claimCategory() {
        return Optional.of(InteractionCategory.HEALING);
    }

    @Override
    public boolean isAdmissibleDuring(@Nullable Activity activity) {
        return activity == Activity.WORK || activity == Activity.MEET || activity == Activity.IDLE;
    }

    @Override
    @Nullable
    public SituationalRequest.CatalogBehavior evaluate(@Nonnull ServerLevel level,
                                                       @Nonnull BaseVillager villager,
                                                       @Nonnull BehaviorInvocation invocation) {
        if (!this.scanner.canSupplyAnyPotion(villager)) {
            return null;
        }

        List<SensedEntity> sensedEntities = villager.getSettlementsBrain()
                .getMemory(MemoryTypeRegistry.NEARBY_SENSED_ENTITIES)
                .orElse(PerceivedEntities.empty())
                .entities();
        TargetTypeFilter targetTypeFilter = invocation.arguments().targetTypeFilter();
        long gameTime = level.getGameTime();
        CivilDateTime now = new CivilDateTime(level.getDayTime());

        LivingEntity mostHurt = null;
        float lowestHealthFraction = Float.POSITIVE_INFINITY;
        for (int index = 0; index < sensedEntities.size(); index++) {
            LivingEntity candidate = sensedEntities.get(index).entity();
            if (!this.scanner.isEligibleRecipient(villager, candidate)
                    || !admitsType(targetTypeFilter, candidate)
                    || this.targetClaims.isHeld(candidate.getUUID(), InteractionCategory.HEALING, gameTime, now)) {
                continue;
            }

            float healthFraction = candidate.getHealth() / candidate.getMaxHealth();
            // Skip a friendly with no allowed potion in supply, such as one already regenerating, which the behavior would reject
            if (healthFraction < lowestHealthFraction && this.scanner.chooseTier(villager, candidate) != null) {
                mostHurt = candidate;
                lowestHealthFraction = healthFraction;
            }
        }

        if (mostHurt == null) {
            return null;
        }
        return new SituationalRequest.CatalogBehavior(invocation.behaviorKey(), mostHurt);
    }

    private static boolean admitsType(@Nullable TargetTypeFilter targetTypeFilter, LivingEntity candidate) {
        // The registry returns the interned id, so the lookup allocates nothing.
        return targetTypeFilter == null
                || targetTypeFilter.admitsTargetType(BuiltInRegistries.ENTITY_TYPE.getKey(candidate.getType()));
    }

}
