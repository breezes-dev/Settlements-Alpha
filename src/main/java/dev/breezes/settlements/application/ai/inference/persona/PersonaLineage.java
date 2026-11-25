package dev.breezes.settlements.application.ai.inference.persona;

import dev.breezes.settlements.domain.personality.ParentPersona;
import dev.breezes.settlements.domain.personality.PersonaLineageSnapshot;

import javax.annotation.Nullable;

/**
 * The parents' character sketches for a bred villager's request. A parent without a sketch has an empty one.
 */
public record PersonaLineage(Side parentA, Side parentB) {

    /**
     * One parent's whole character sketch.
     */
    public record Side(String characterSketch) {
    }

    /**
     * Returns the lineage of the snapshot, or null when neither parent has a character sketch.
     */
    @Nullable
    public static PersonaLineage fromDomain(PersonaLineageSnapshot snapshot) {
        if (!snapshot.hasAnyCharacterSketch()) {
            return null;
        }

        return new PersonaLineage(sideOf(snapshot.parentA()), sideOf(snapshot.parentB()));
    }

    private static Side sideOf(ParentPersona parent) {
        return new Side(parent.characterSketch());
    }

}
