package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.petting.PetAnimalBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.petting.PetAnimalConfig;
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
 * Lets a villager act on an adopted intention to pet the closest unclaimed pettable animal it senses during free time.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class PetAnimalIntentionRule implements IntentionSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(5);
    private static final ClockTicksRange SPACING_FROM_EFFECT = ClockTicksRange.between(ClockTicks.seconds(45), ClockTicks.seconds(90));
    private static final ClockTicksRange FAILED_ATTEMPT_THROTTLE = ClockTicksRange.between(ClockTicks.seconds(15), ClockTicks.seconds(30));

    private static final SituationalCadence CADENCE = SituationalCadence.spacedFromEffect(BehaviorKey.PET_ANIMAL, SPACING_FROM_EFFECT)
            .withFailedAttemptThrottle(FAILED_ATTEMPT_THROTTLE);

    private final PetAnimalConfig config;
    private final InteractionTargetClaims targetClaims;

    @Override
    public BehaviorKey behaviorKey() {
        return BehaviorKey.PET_ANIMAL;
    }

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
    public Optional<InteractionCategory> claimCategory() {
        return Optional.of(InteractionCategory.PETTING);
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
        List<SensedEntity> sensedEntities = villager.getSettlementsBrain()
                .getMemory(MemoryTypeRegistry.NEARBY_SENSED_ENTITIES)
                .orElse(PerceivedEntities.empty())
                .entities();
        TargetTypeFilter targetTypeFilter = invocation.arguments().targetTypeFilter();
        long gameTime = level.getGameTime();
        CivilDateTime now = new CivilDateTime(level.getDayTime());

        LivingEntity closestAnimal = null;
        double closestDistanceSquared = Double.POSITIVE_INFINITY;
        // The perception snapshot can outlive movement by either entity, so measure the current distance.
        for (int index = 0; index < sensedEntities.size(); index++) {
            LivingEntity animal = sensedEntities.get(index).entity();
            if (!PetAnimalBehavior.isPettable(animal, level)
                    || !this.isWithinScanRange(villager, animal)
                    || !admitsType(targetTypeFilter, animal)
                    || this.targetClaims.isHeld(animal.getUUID(), InteractionCategory.PETTING, gameTime, now)) {
                continue;
            }

            double distanceSquared = villager.distanceToSqr(animal);
            if (distanceSquared < closestDistanceSquared) {
                closestAnimal = animal;
                closestDistanceSquared = distanceSquared;
            }
        }

        if (closestAnimal == null) {
            return null;
        }
        return new SituationalRequest.CatalogBehavior(invocation.behaviorKey(), closestAnimal);
    }

    private boolean isWithinScanRange(BaseVillager villager, LivingEntity animal) {
        double horizontalRange = this.config.horizontalScanRange();
        double deltaX = animal.getX() - villager.getX();
        double deltaZ = animal.getZ() - villager.getZ();
        return deltaX * deltaX + deltaZ * deltaZ <= horizontalRange * horizontalRange
                && Math.abs(animal.getY() - villager.getY()) <= this.config.verticalScanRange();
    }

    private static boolean admitsType(@Nullable TargetTypeFilter targetTypeFilter, LivingEntity animal) {
        // The registry returns the interned id, so the lookup allocates nothing.
        return targetTypeFilter == null
                || targetTypeFilter.admitsTargetType(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()));
    }

}
