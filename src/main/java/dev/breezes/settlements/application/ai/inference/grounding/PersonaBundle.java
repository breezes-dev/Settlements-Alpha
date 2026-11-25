package dev.breezes.settlements.application.ai.inference.grounding;

import dev.breezes.settlements.application.ai.dialogue.DialogueFacet;
import dev.breezes.settlements.domain.genetics.GeneSignal;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

import java.util.List;

/**
 * Persona grounding for an inference request. Field names are the wire keys.
 */
@Builder
@Getter
public final class PersonaBundle {

    private final String name;

    private final String profession;

    /**
     * Raw gene signals, since SIS owns the phrasing.
     */
    @Singular
    private final List<GeneSignal> geneSignals;

    private final String characterSketch;

    @Singular
    private final List<DialogueFacet> facets;

    private final Anchors anchors;

}
