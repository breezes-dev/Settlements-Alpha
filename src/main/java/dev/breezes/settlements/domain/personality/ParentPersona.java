package dev.breezes.settlements.domain.personality;

import org.apache.commons.lang3.Validate;

/**
 * One parent's character sketch as captured at a bred child's birth: the parent's whole sketch, or empty when the
 * parent had no {@link PersonalityStatus#READY} persona.
 *
 * @param characterSketch at most {@link VillagerPersonality#CHARACTER_SKETCH_MAX_CODE_POINTS} code points
 */
public record ParentPersona(String characterSketch) {

    public ParentPersona {
        Validate.notNull(characterSketch, "Parent character sketch must not be null");
        Validate.isTrue(characterSketch.codePointCount(0, characterSketch.length()) <= VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS,
                "Parent character sketch must be at most %d code points", VillagerPersonality.CHARACTER_SKETCH_MAX_CODE_POINTS);
    }

    public static ParentPersona unknown() {
        return new ParentPersona("");
    }

    public boolean hasCharacterSketch() {
        return !this.characterSketch.isEmpty();
    }

}
