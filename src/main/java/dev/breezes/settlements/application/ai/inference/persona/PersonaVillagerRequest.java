package dev.breezes.settlements.application.ai.inference.persona;

import dev.breezes.settlements.domain.genetics.GeneSignal;
import dev.breezes.settlements.domain.personality.OriginType;
import dev.breezes.settlements.domain.personality.PersonaLineageSnapshot;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * One villager's entry in a PERSONA request. Build it from domain values with {@link #fromDomain}.
 *
 * @param geneSignals one signal per gene dimension, in {@code GeneType} declaration order; stored as an immutable copy
 * @param lineage     null, and so omitted from the wire, when no parent has a character sketch
 */
@Builder
public record PersonaVillagerRequest(
        UUID villagerId,
        OriginType spawnType,
        boolean isNitwit,
        List<GeneSignal> geneSignals,
        @Nullable PersonaLineage lineage
) {

    public PersonaVillagerRequest {
        Validate.notNull(villagerId, "PERSONA villager request id must not be null");
        Validate.notNull(spawnType, "PERSONA villager request %s needs a spawn type", villagerId);
        Validate.notEmpty(geneSignals, "PERSONA villager request %s needs gene signals", villagerId);
        geneSignals = List.copyOf(geneSignals);
    }

    /**
     * Returns the request mapped from domain values. The lineage is present only when a parent has a character sketch.
     */
    public static PersonaVillagerRequest fromDomain(UUID villagerId,
                                                    OriginType spawnType,
                                                    boolean isNitwit,
                                                    List<GeneSignal> geneSignals,
                                                    PersonaLineageSnapshot lineageSnapshot) {
        return PersonaVillagerRequest.builder()
                .villagerId(villagerId)
                .spawnType(spawnType)
                .isNitwit(isNitwit)
                .geneSignals(geneSignals)
                .lineage(PersonaLineage.fromDomain(lineageSnapshot))
                .build();
    }

}
