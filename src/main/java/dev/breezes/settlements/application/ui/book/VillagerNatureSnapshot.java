package dev.breezes.settlements.application.ui.book;

import dev.breezes.settlements.domain.genetics.GeneType;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Snapshot of a villager's nature. The character sketch is present exactly when the persona state is
 * {@link VillagerPersonaState#WRITTEN}.
 *
 * @param geneValues one value per gene in {@link GeneType#VALUES} order, copied into an immutable list
 */
@Builder
public record VillagerNatureSnapshot(
        VillagerPersonaState personaState,
        @Nullable String characterSketch,
        List<Double> geneValues
) {

    public VillagerNatureSnapshot {
        Validate.isTrue((personaState == VillagerPersonaState.WRITTEN) == (characterSketch != null),
                "characterSketch must be present exactly when personaState is WRITTEN");
        Validate.isTrue(geneValues.size() == GeneType.VALUES.length,
                "geneValues must have exactly %d entries", GeneType.VALUES.length);
        geneValues = List.copyOf(geneValues);
    }

}
