package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.IBehaviorCatalog;
import dev.breezes.settlements.domain.animal.PetOwnershipTable.Bond;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetState;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.VillagerPetBonds;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.persistence.PetOwnershipSavedData;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Builder for a villager's Pets snapshot. Confined to the server thread.
 */
@ServerSide
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerPetsSnapshotBuilder {

    private final VillagerPetCountLimitLookup countLimitLookup;
    private final IBehaviorCatalog behaviorCatalog;

    /**
     * Builds a snapshot holding at most {@link VillagerPetsLimits#MAX_PETS} of the villager's recorded pets, in the
     * order they were bonded. A pet whose type is not registered is neither listed nor counted as left out, unless it
     * comes after the last listed pet.
     */
    public VillagerPetsSnapshot build(@Nonnull BaseVillager villager) {
        MinecraftServer server = Objects.requireNonNull(villager.level().getServer(), "villager's server");
        PetOwnershipSavedData record = PetOwnershipSavedData.get(server);
        ResourceKey<Level> readerDimension = villager.level().dimension();

        List<VillagerPetCountLimitEntry> countLimits = this.countLimitLookup
                .rowsFor(villager.getProfession(), villager.getExpertise(), villager.getUUID(), record)
                .stream()
                .map(this::describeCountLimit)
                .toList();

        return buildWithinPetLimit(record.bondsOf(villager.getUUID()).iterator(),
                record.countOf(villager.getUUID()),
                bond -> describePet(bond, server, readerDimension),
                countLimits);
    }

    /**
     * Builds a snapshot listing at most {@link VillagerPetsLimits#MAX_PETS} pets, reading no bond past the last one.
     *
     * @param bondCount how many bonds the iterator holds
     * @param describe  the listed pet for a bond, or null for a bond that cannot be listed
     */
    static VillagerPetsSnapshot buildWithinPetLimit(Iterator<Bond> bonds,
                                                    int bondCount,
                                                    Function<Bond, VillagerListedPet> describe,
                                                    List<VillagerPetCountLimitEntry> countLimits) {
        List<VillagerListedPet> pets = new ArrayList<>(Math.min(bondCount, VillagerPetsLimits.MAX_PETS));
        int skippedCount = 0;
        while (pets.size() < VillagerPetsLimits.MAX_PETS && bonds.hasNext()) {
            VillagerListedPet pet = describe.apply(bonds.next());
            if (pet == null) {
                skippedCount++;
                continue;
            }
            pets.add(pet);
        }

        return VillagerPetsSnapshot.builder()
                .pets(pets)
                .petsLeftOut(bondCount - pets.size() - skippedCount)
                .countLimits(countLimits)
                .build();
    }

    /**
     * Null when the bond's pet type is not a registered entity type.
     */
    @Nullable
    private static VillagerListedPet describePet(Bond bond,
                                                 MinecraftServer server,
                                                 ResourceKey<Level> readerDimension) {
        ResourceLocation petTypeId = ResourceLocation.tryParse(bond.petTypeId());
        // The registry answers an unknown id with its default type, so ask whether it holds the id
        if (petTypeId == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(petTypeId)) {
            return null;
        }

        PetState state = VillagerPetBonds.currentStateOf(server, bond.petId());
        return VillagerListedPet.builder()
                .petId(bond.petId())
                .petTypeId(petTypeId)
                .state(state == null ? null : VillagerListedPetState.seenFrom(state, readerDimension))
                .build();
    }

    private VillagerPetCountLimitEntry describeCountLimit(PetCountLimitRow row) {
        return VillagerPetCountLimitEntry.builder()
                .iconItemId(this.behaviorCatalog.getDisplayInfo(row.behavior())
                        .map(BehaviorDisplayMetadata::iconItemId)
                        .orElse(ResourceLocation.withDefaultNamespace("paper")))
                .petTypeId(BuiltInRegistries.ENTITY_TYPE.getKey(row.petType().get()))
                .countLimit(row.countLimit())
                .build();
    }

}
