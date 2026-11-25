package dev.breezes.settlements.domain.personality;

import org.apache.commons.lang3.Validate;

/**
 * Transient birth-time capture of both parents' character sketches for a bred villager. Held on the child only until
 * the persona sweep consumes it into the request.
 */
public record PersonaLineageSnapshot(ParentPersona parentA, ParentPersona parentB) {

    public PersonaLineageSnapshot {
        Validate.notNull(parentA, "Lineage parent A must not be null");
        Validate.notNull(parentB, "Lineage parent B must not be null");
    }

    public static PersonaLineageSnapshot empty() {
        return new PersonaLineageSnapshot(ParentPersona.unknown(), ParentPersona.unknown());
    }

    public boolean hasAnyCharacterSketch() {
        return this.parentA.hasCharacterSketch() || this.parentB.hasCharacterSketch();
    }

}
