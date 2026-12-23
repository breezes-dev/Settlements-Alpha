package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.naming.NamePetBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.naming.NamePetConfig;
import dev.breezes.settlements.application.economy.demand.DemandSignalService;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.perception.PerceivedEntities;
import dev.breezes.settlements.domain.ai.perception.SensedEntity;
import dev.breezes.settlements.domain.ai.situational.SituationalAdmissionMode;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import dev.breezes.settlements.infrastructure.minecraft.data.naming.PetNamePoolDataManager;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import dev.breezes.settlements.shared.util.RandomUtil;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Situational rule that sends a villager with a name tag to a nameless pet of its own that it senses off hours and wants
 * to name.
 * <p>
 * The villager decides once per pet whether it wants to name it. The rule posts the request for a name tag, and only for
 * a pet the villager wants to name.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class NamePetSituationalRule implements CodeOwnedSituationalRule {

    private static final ClockTicks PROBE_INTERVAL = ClockTicks.seconds(5);

    private static final SituationalCadence CADENCE = SituationalCadence.throttledAfterFailedAttempts(
            BehaviorKey.NAME_PET, ClockTicksRange.between(ClockTicks.seconds(15), ClockTicks.seconds(30)));

    private static final ItemMatch NAME_TAG_DEMAND_KEY = new ItemMatch.ItemRef(
            ResourceLocation.withDefaultNamespace("name_tag"));
    // Below what villagers ask for food and work supplies, so a name never comes before either
    private static final int NAME_TAG_PRIORITY_BOOST = 20;
    // A request without its own price offers far less than a name tag sells for
    private static final int NAME_TAG_OFFERED_PRICE = 12;

    private final NamePetConfig config;
    private final PetNamePoolDataManager petNames;
    private final DemandSignalService demandSignals;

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
        return activity == Activity.MEET || activity == Activity.IDLE;
    }

    @Override
    @Nullable
    public SituationalRequest.CatalogBehavior evaluate(@Nonnull ServerLevel level, @Nonnull BaseVillager villager) {
        if (!villager.hasSettlementsInventory()) {
            return null;
        }

        LivingEntity pet = this.findPetToName(level, villager);
        if (pet == null) {
            return null;
        }

        if (villager.getSettlementsInventory().containsOrBypassed(Items.NAME_TAG)) {
            return new SituationalRequest.CatalogBehavior(BehaviorKey.NAME_PET, pet);
        }

        // Posting again would write the villager's saved requests at every probe
        if (!this.demandSignals.hasSignal(villager, NAME_TAG_DEMAND_KEY)) {
            this.demandSignals.emit(villager, NAME_TAG_DEMAND_KEY, 1, NAME_TAG_PRIORITY_BOOST,
                    NAME_TAG_OFFERED_PRICE, this.getClass().getSimpleName(), level.getGameTime());
        }
        return null;
    }

    @Nullable
    private LivingEntity findPetToName(ServerLevel level, BaseVillager villager) {
        List<SensedEntity> sensedEntities = villager.getSettlementsBrain()
                .getMemory(MemoryTypeRegistry.NEARBY_SENSED_ENTITIES)
                .orElse(PerceivedEntities.empty())
                .entities();
        for (int index = 0; index < sensedEntities.size(); index++) {
            LivingEntity entity = sensedEntities.get(index).entity();
            if (NamePetBehavior.isNamelessPetOf(villager, entity) && this.ownerWantsToName(level, entity)) {
                return entity;
            }
        }
        return null;
    }

    /**
     * Returns the owner's saved decision on the pet, first making and saving one if there is none. Returns false
     * without deciding for a kind of pet that has no names.
     */
    private boolean ownerWantsToName(ServerLevel level, LivingEntity pet) {
        // Not a decision, so the pet is considered again once a pack adds names for its kind
        if (this.petNames.poolFor(BuiltInRegistries.ENTITY_TYPE.getKey(pet.getType())).isEmpty()) {
            return false;
        }

        PetOwnershipSavedData record = PetOwnershipSavedData.get(level);
        Boolean savedDecision = record.namingDecisionOf(pet.getUUID());
        if (savedDecision != null) {
            return savedDecision;
        }

        boolean wantsToName = RandomUtil.chance(this.config.namingChance());
        record.saveNamingDecision(pet.getUUID(), wantsToName);
        return wantsToName;
    }

}
