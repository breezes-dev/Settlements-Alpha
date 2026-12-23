package dev.breezes.settlements.infrastructure.minecraft.data.naming;

import dev.breezes.settlements.domain.animal.naming.PetNameFile;
import dev.breezes.settlements.domain.animal.naming.PetNameFileCodec;
import dev.breezes.settlements.domain.animal.naming.PetNamePool;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.infrastructure.minecraft.data.framework.CodecJsonDataManager;
import jakarta.inject.Inject;
import lombok.CustomLog;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Loads pet name files from every namespace into a pool for each kind of pet, replaced on each reload.
 * <p>
 * New file ids contribute names, and a pack replaces a file by overriding its id. Names retain file id order, then
 * each file's own order.
 */
@CustomLog(topic = "resource_loading")
public final class PetNamePoolDataManager extends CodecJsonDataManager<PetNameFile> {

    private static final String DIRECTORY_PATH = "settlements/names/pets";

    private Map<ResourceLocation, PetNamePool> poolsByPetTypeId = Map.of();

    @Inject
    public PetNamePoolDataManager() {
        super(DIRECTORY_PATH, PetNameFileCodec.CODEC);
    }

    @Override
    protected String label() {
        return "pet name";
    }

    @Override
    protected void onReloaded(@Nonnull Map<ResourceLocation, PetNameFile> values) {
        Map<ResourceLocation, PetNamePool> pools = new HashMap<>();
        for (PetNameFile file : values.values()) {
            for (ResourceLocation petTypeId : file.petTypeIds()) {
                pools.merge(petTypeId, file.names(), PetNamePool::followedBy);
            }
        }
        this.poolsByPetTypeId = Map.copyOf(pools);

        if (this.poolsByPetTypeId.isEmpty()) {
            log.error("No pet names are loaded from {}; villagers cannot name their pets", DIRECTORY_PATH);
        }
    }

    /**
     * Returns the names for pets of the entity type, or an empty pool when no file covers it.
     */
    public PetNamePool poolFor(@Nonnull ResourceLocation petTypeId) {
        return this.poolsByPetTypeId.getOrDefault(petTypeId, PetNamePool.EMPTY);
    }

    /**
     * Returns the everyday names of the other kinds of pet that pets of the entity type are never given, each once and
     * in no set order. Names are told apart by their text. Possibly empty.
     */
    public List<TranslatableName> everydayNamesOnlyOtherKindsHave(@Nonnull ResourceLocation petTypeId) {
        PetNamePool ownNames = this.poolFor(petTypeId);
        Set<String> seenTexts = Stream.concat(ownNames.everydayNames().stream(), ownNames.rareNames().stream())
                .map(TranslatableName::text)
                .collect(Collectors.toCollection(HashSet::new));

        List<TranslatableName> names = new ArrayList<>();
        for (PetNamePool pool : this.poolsByPetTypeId.values()) {
            for (TranslatableName name : pool.everydayNames()) {
                if (seenTexts.add(name.text())) {
                    names.add(name);
                }
            }
        }
        return names;
    }

}
