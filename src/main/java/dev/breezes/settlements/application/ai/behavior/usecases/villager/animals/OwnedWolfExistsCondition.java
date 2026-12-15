package dev.breezes.settlements.application.ai.behavior.usecases.villager.animals;

import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.entities.wolves.SettlementsWolf;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import lombok.Getter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Finds owned wolves within scan range that satisfy an optional extra predicate.
 * The predicate keeps this class reusable: callers supply what "eligible" means
 * (e.g. hurt, dirty) without embedding that logic here.
 */
public class OwnedWolfExistsCondition implements ICondition<BaseVillager> {

    private final int scanRangeHorizontal;
    private final int scanRangeVertical;
    private final Predicate<SettlementsWolf> wolfFilter;

    @Getter
    private List<SettlementsWolf> targets;

    public OwnedWolfExistsCondition(int scanRangeHorizontal,
                                    int scanRangeVertical,
                                    @Nonnull Predicate<SettlementsWolf> wolfFilter) {
        this.scanRangeHorizontal = scanRangeHorizontal;
        this.scanRangeVertical = scanRangeVertical;
        this.wolfFilter = wolfFilter;
        this.targets = Collections.emptyList();
    }

    @Override
    public boolean test(@Nullable BaseVillager villager) {
        if (villager == null) {
            this.targets = Collections.emptyList();
            return false;
        }

        Optional<SettlementsWolf> target = this.findFirstMatchingOwnedWolf(villager);
        this.targets = target.map(Collections::singletonList).orElse(Collections.emptyList());
        return target.isPresent();
    }

    private Optional<SettlementsWolf> findFirstMatchingOwnedWolf(@Nonnull BaseVillager villager) {
        if (!(villager.level() instanceof ServerLevel serverLevel)) {
            return Optional.empty();
        }

        List<UUID> ownedWolfIds = PetOwnershipSavedData.get(serverLevel)
                .petIdsOf(villager.getUUID(), EntityRegistry.SETTLEMENTS_WOLF.get());
        AABB scanBox = villager.getBoundingBox()
                .inflate(this.scanRangeHorizontal, this.scanRangeVertical, this.scanRangeHorizontal);
        for (UUID ownedWolfId : ownedWolfIds) {
            if (serverLevel.getEntity(ownedWolfId) instanceof SettlementsWolf wolf
                    && this.isEligible(wolf, villager, scanBox)) {
                return Optional.of(wolf);
            }
        }
        return Optional.empty();
    }

    private boolean isEligible(@Nonnull SettlementsWolf wolf,
                               @Nonnull BaseVillager villager,
                               @Nonnull AABB scanBox) {
        return wolf.isAlive()
                && !wolf.isRemoved()
                && villager.getUUID().equals(wolf.getOwnerUUID())
                && scanBox.intersects(wolf.getBoundingBox())
                && this.wolfFilter.test(wolf);
    }

}
