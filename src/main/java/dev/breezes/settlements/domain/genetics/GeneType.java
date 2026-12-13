package dev.breezes.settlements.domain.genetics;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public enum GeneType {

    STRENGTH("STR"),
    CONSTITUTION("CON"),
    AGILITY("AGI"),
    INTELLIGENCE("INT"),
    WILL("WIL"),
    CHARISMA("CHA"),
    ;

    /**
     * Cached result of {@link #values()}
     */
    public static final GeneType[] VALUES = values();

    private final String abbreviation;

}
