package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import java.util.function.Function;
import java.util.function.ToIntBiFunction;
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
     * A fitted line as two parts drawn one after the other, so a caller can draw each in its own weight.
     *
     * @param keptText the part of the line that was kept
     * @param ending   {@link #ELLIPSIS} when the line was cut, or empty when it was kept whole or the room held nothing
     */
    public record FittedLine(String keptText, String ending) {

        /**
         * Returns the kept text followed by the ending.
         */
        public String joinedText() {
            return this.keptText + this.ending;
        }

    }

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
        return fitToRoomInTwoParts(line, roomWidth,
                (keptText, ending) -> widthOfText.applyAsInt(keptText + ending)).joinedText();
    }

    /**
     * Fits the line to its room as {@link #fitToRoom} does, returning the kept text and its ending apart so each can be
     * drawn in its own weight. Each candidate is measured as its kept text followed by its ending.
     *
     * @param roomWidth                the widest the result may be, in the units widthOfKeptTextAndEnding measures
     * @param widthOfKeptTextAndEnding the width of the kept text in the line's weight followed by the ending in the
     *                                 ellipsis's weight, measured together as drawn so that rounding applies once
     */
    public static FittedLine fitToRoomInTwoParts(@Nonnull String line, int roomWidth,
                                                 @Nonnull ToIntBiFunction<String, String> widthOfKeptTextAndEnding) {
        if (widthOfKeptTextAndEnding.applyAsInt(line, "") <= roomWidth) {
            return new FittedLine(line, "");
        }
        if (widthOfKeptTextAndEnding.applyAsInt("", ELLIPSIS) > roomWidth) {
            return new FittedLine("", "");
        }

        // A longer prefix is never narrower, so the first prefix that overflows ends the search
        String fittedText = "";
        int prefixEnd = 0;
        while (prefixEnd < line.length()) {
            prefixEnd = line.offsetByCodePoints(prefixEnd, 1);
            String candidate = line.substring(0, prefixEnd).stripTrailing();
            if (widthOfKeptTextAndEnding.applyAsInt(candidate, ELLIPSIS) > roomWidth) {
                break;
            }
            fittedText = candidate;
        }
        return new FittedLine(fittedText, ELLIPSIS);
    }

    /**
     * Fits a line to its available width, preserving the surrounding text by shortening the name first. Returns the
     * original line unchanged if it fits. When the line with just an ellipsis in place of the name is too wide, fits
     * the original line as a whole. Each fit keeps the longest prefix that fits with an ellipsis and trims trailing
     * whitespace before it. If even the ellipsis alone exceeds the available width, returns an empty string.
     *
     * @param lineAroundName inserts the supplied text in place of the name and preserves the surrounding text
     * @param roomWidth      the maximum width in the units widthOfText measures, at least zero
     * @param widthOfText    a function that measures the complete candidate line as drawn
     */
    public static String fitToRoomCuttingNameFirst(@Nonnull String name,
                                                   @Nonnull Function<String, String> lineAroundName,
                                                   int roomWidth,
                                                   @Nonnull ToIntFunction<String> widthOfText) {
        FittedLine fittedName = fitToRoomInTwoParts(name, roomWidth,
                (keptText, ending) -> widthOfText.applyAsInt(lineAroundName.apply(keptText + ending)));
        // An empty fitted name can signal overflow, so fit the original line to enforce the width limit
        if (fittedName.keptText().isEmpty() && fittedName.ending().isEmpty()) {
            return fitToRoom(lineAroundName.apply(name), roomWidth, widthOfText);
        }
        return lineAroundName.apply(fittedName.joinedText());
    }

}
