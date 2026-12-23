package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameCatConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameWolfConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric.SummonAlchemicalSlimeConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.mason.CarveTuffieConfig;
import dev.breezes.settlements.application.ai.catalog.BehaviorPoolResolver;
import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.WeightedBehavior;
import dev.breezes.settlements.domain.animal.PetCountLimit;
import dev.breezes.settlements.domain.entities.Expertise;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import jakarta.inject.Inject;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Answers which kinds of pet a villager's profession takes in, and how many of each the villager keeps and may keep.
 */
@ServerScope
public final class VillagerPetCountLimitLookup {

    private record PetGivingBehavior(Supplier<? extends EntityType<?>> petType,
                                     ToIntFunction<Expertise> ownershipLimitAt) {
    }

    private final BehaviorPoolResolver poolResolver;
    private final Map<BehaviorKey, PetGivingBehavior> petGivingBehaviors;

    @Inject
    VillagerPetCountLimitLookup(BehaviorPoolResolver poolResolver,
                                TameWolfConfig tameWolfConfig,
                                TameCatConfig tameCatConfig,
                                SummonAlchemicalSlimeConfig summonSlimeConfig,
                                CarveTuffieConfig carveTuffieConfig) {
        this.poolResolver = poolResolver;
        // Keep the lambdas: naming an EntityRegistry field here directly would load the registry when this is built, which
        // fails in tests, where the game is not running
        this.petGivingBehaviors = Map.of(
                BehaviorKey.TAME_WOLF, new PetGivingBehavior(
                        () -> EntityRegistry.SETTLEMENTS_WOLF.get(), tameWolfConfig::ownershipLimitAt),
                BehaviorKey.TAME_CAT, new PetGivingBehavior(
                        () -> EntityRegistry.SETTLEMENTS_CAT.get(), tameCatConfig::ownershipLimitAt),
                BehaviorKey.SUMMON_ALCHEMICAL_SLIME, new PetGivingBehavior(
                        () -> EntityRegistry.ALCHEMICAL_SLIME.get(), summonSlimeConfig::ownershipLimitAt),
                BehaviorKey.CARVE_TUFFIE, new PetGivingBehavior(
                        () -> EntityRegistry.TUFFIE.get(), carveTuffieConfig::ownershipLimitAt));
    }

    /**
     * The villager's rows in the order of its profession's behaviors, counting its recorded pets whether or not they
     * are loaded. Empty when the profession takes in no pets.
     */
    public List<PetCountLimitRow> rowsFor(@Nonnull VillagerProfessionKey profession,
                                          @Nonnull Expertise expertise,
                                          @Nonnull UUID villagerId,
                                          @Nonnull PetOwnershipSavedData record) {
        return this.rowsFor(profession, expertise, petType -> record.countOf(villagerId, petType.get()));
    }

    List<PetCountLimitRow> rowsFor(VillagerProfessionKey profession,
                                   Expertise expertise,
                                   ToIntFunction<Supplier<? extends EntityType<?>>> keptCountOf) {
        List<PetCountLimitRow> rows = new ArrayList<>();
        for (WeightedBehavior behavior : this.poolResolver.resolve(profession)) {
            BehaviorKey key = behavior.key();
            PetGivingBehavior petGiving = this.petGivingBehaviors.get(key);
            if (petGiving == null) {
                continue;
            }

            rows.add(PetCountLimitRow.builder()
                    .behavior(key)
                    .petType(petGiving.petType())
                    .countLimit(PetCountLimit.at(expertise, keptCountOf.applyAsInt(petGiving.petType()), petGiving.ownershipLimitAt()))
                    .build());
        }

        return rows;
    }

}
