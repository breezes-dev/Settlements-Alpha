package dev.breezes.settlements.domain.personality;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

/**
 * The persisted persona of a villager: SIS-authored text, written once, and the {@link PersonalityStatus} that says
 * whether it exists yet.
 * <p>
 * A {@link PersonalityStatus#READY} persona holds all three texts, each non-empty, within its bound in code points,
 * and normalized per {@link #isNormalizedText(String)}.
 * A {@link PersonalityStatus#PENDING} persona holds three empty texts.
 *
 * @param characterSketch who the villager is, in the third person
 * @param phrasing        how the villager puts a thought into words
 * @param delivery        how the villager sounds when they speak
 */
@Builder
public record VillagerPersonality(PersonalityStatus status,
                                  String characterSketch,
                                  String phrasing,
                                  String delivery) {

    public static final int CHARACTER_SKETCH_MAX_CODE_POINTS = 1000;
    public static final int PHRASING_MAX_CODE_POINTS = 300;
    public static final int DELIVERY_MAX_CODE_POINTS = 300;

    private static final int NEXT_LINE = 0x85;

    /**
     * Code points that are default-ignorable without being format characters, as inclusive ranges. Listed rather than
     * read from a character property, since Java exposes no Default_Ignorable_Code_Point.
     */
    private static final int[][] DEFAULT_IGNORABLE_RANGES = {
            {0x034F, 0x034F}, {0x115F, 0x1160}, {0x17B4, 0x17B5}, {0x180B, 0x180D}, {0x180F, 0x180F},
            {0x2065, 0x2065}, {0x3164, 0x3164}, {0xFE00, 0xFE0F}, {0xFFA0, 0xFFA0}, {0xFFF0, 0xFFF8},
            {0xE0000, 0xE0000}, {0xE0002, 0xE001F}, {0xE0080, 0xE0FFF}
    };

    public VillagerPersonality {
        Validate.notNull(status, "Persona status must not be null");
        Validate.notNull(characterSketch, "Persona character sketch must not be null");
        Validate.notNull(phrasing, "Persona phrasing must not be null");
        Validate.notNull(delivery, "Persona delivery must not be null");

        if (status == PersonalityStatus.PENDING) {
            Validate.isTrue(characterSketch.isEmpty() && phrasing.isEmpty() && delivery.isEmpty(),
                    "A pending persona must hold no text");
        } else {
            validateReadyText("character sketch", characterSketch, CHARACTER_SKETCH_MAX_CODE_POINTS);
            validateReadyText("phrasing", phrasing, PHRASING_MAX_CODE_POINTS);
            validateReadyText("delivery", delivery, DELIVERY_MAX_CODE_POINTS);
        }
    }

    public static VillagerPersonality pending() {
        return VillagerPersonality.builder()
                .status(PersonalityStatus.PENDING)
                .characterSketch("")
                .phrasing("")
                .delivery("")
                .build();
    }

    private static void validateReadyText(String fieldName, String text, int maxCodePoints) {
        Validate.notEmpty(text, "A ready persona's %s must not be empty", fieldName);
        Validate.isTrue(text.codePointCount(0, text.length()) <= maxCodePoints,
                "A ready persona's %s must be at most %d code points", fieldName, maxCodePoints);
        Validate.isTrue(isNormalizedText(text), "A ready persona's %s must be normalized", fieldName);
    }

    /**
     * Whether the string holds no removed character, has only single ASCII spaces as white space between other
     * characters, and has none at either end. The empty string is not normalized.
     */
    public static boolean isNormalizedText(String text) {
        boolean previousWasSpace = true;
        for (int index = 0; index < text.length(); ) {
            int codePoint = text.codePointAt(index);
            index += Character.charCount(codePoint);

            if (isWhiteSpace(codePoint)) {
                if (codePoint != ' ' || previousWasSpace) {
                    return false;
                }
                previousWasSpace = true;
                continue;
            }
            if (isRemovedCharacter(codePoint)) {
                return false;
            }
            previousWasSpace = false;
        }

        return !previousWasSpace;
    }

    // The Unicode White_Space property: Java's space separators, plus the controls that are white space
    private static boolean isWhiteSpace(int codePoint) {
        return (codePoint >= '\t' && codePoint <= '\r') || codePoint == NEXT_LINE || Character.isSpaceChar(codePoint);
    }

    /**
     * Whether the code point, which is not white space, is a control, a format character, default-ignorable, private
     * use, or a noncharacter.
     */
    private static boolean isRemovedCharacter(int codePoint) {
        int type = Character.getType(codePoint);
        if (type == Character.CONTROL || type == Character.FORMAT || type == Character.PRIVATE_USE) {
            return true;
        }
        for (int[] range : DEFAULT_IGNORABLE_RANGES) {
            if (codePoint >= range[0] && codePoint <= range[1]) {
                return true;
            }
        }
        // Noncharacters are unassigned to Java, which keeps every other unassigned code point
        return (codePoint >= 0xFDD0 && codePoint <= 0xFDEF) || (codePoint & 0xFFFE) == 0xFFFE;
    }

}
