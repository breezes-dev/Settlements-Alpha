package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import java.util.function.ToIntFunction;

/**
 * Fits a line of text to the room it is drawn in, on one line.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OneLineFitting {

    /**
     * What a cut line ends with: the single-character horizontal ellipsis.
     */
    public static final String ELLIPSIS = "…";

    /**
     * Fits the line to its room. A line no wider than its room comes back unchanged. A wider one is cut to its longest
     * prefix that fits with the ellipsis appended, its trailing whitespace trimmed before the ellipsis.
     * <p>
     * A room narrower than the ellipsis alone gets the empty string, so the result is never wider than its room.
     *
     * @param roomWidth   the widest the result may be, in the units widthOfText measures
     * @param widthOfText the width of a string as drawn, counted as Font.width counts it
     */
    public static String fitToRoom(@Nonnull String line, int roomWidth, @Nonnull ToIntFunction<String> widthOfText) {
        if (widthOfText.applyAsInt(line) <= roomWidth) {
            return line;
        }
        if (widthOfText.applyAsInt(ELLIPSIS) > roomWidth) {
            return "";
        }

        // A longer prefix is never narrower, so the first prefix that overflows ends the search
        String fitted = ELLIPSIS;
        int prefixEnd = 0;
        while (prefixEnd < line.length()) {
            prefixEnd = line.offsetByCodePoints(prefixEnd, 1);
            String candidate = line.substring(0, prefixEnd).stripTrailing() + ELLIPSIS;
            if (widthOfText.applyAsInt(candidate) > roomWidth) {
                break;
            }
            fitted = candidate;
        }
        return fitted;
    }

}
