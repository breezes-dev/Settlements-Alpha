package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Line wrapping for plain page text.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageLineBreaking {

    /**
     * Wraps text to the requested width, allowing the first code point with nonzero width on each line to exceed it.
     * <p>
     * On overflow, the line breaks at the last space at or before the overflowing code point and discards that space.
     * A break at a leading space can produce an empty line. Without a space to break at, the overflowing code point
     * starts the next line.
     * <p>
     * Newlines end their lines and are discarded. Consecutive newlines leave empty lines, and a trailing newline
     * leaves a final empty line.
     *
     * @param text        the text to wrap
     * @param maxWidth    the wrap threshold in the units widthOfText measures, with values below 1 treated as 1
     * @param widthOfText a function that measures the rendered width of each supplied string
     * @return the lines in input order, or an empty list for empty text
     */
    public static List<String> breakIntoLines(String text, int maxWidth, ToIntFunction<String> widthOfText) {
        int roomWidth = Math.max(maxWidth, 1);
        List<String> lines = new ArrayList<>();
        int lineStart = 0;
        boolean lastBreakWasNewline = false;

        while (lineStart < text.length()) {
            int breakIndex = -1;
            int lastSpaceIndex = -1;
            boolean sawNonZeroWidthCharacter = false;

            int index = lineStart;
            while (index < text.length()) {
                int codePoint = text.codePointAt(index);
                if (codePoint == '\n') {
                    breakIndex = index;
                    break;
                }
                if (codePoint == ' ') {
                    lastSpaceIndex = index;
                }

                int characterWidth = widthOfText.applyAsInt(Character.toString(codePoint));
                // Measure the whole prefix so the width function can round after summing fractional glyph advances
                int lineWidth = widthOfText.applyAsInt(text.substring(lineStart, index + Character.charCount(codePoint)));
                // Breaking before an oversized first code point could leave the next line at the same index, and the
                // loop would never advance
                if (sawNonZeroWidthCharacter && lineWidth > roomWidth) {
                    breakIndex = lastSpaceIndex != -1 ? lastSpaceIndex : index;
                    break;
                }
                sawNonZeroWidthCharacter |= characterWidth != 0;
                index += Character.charCount(codePoint);
            }

            if (breakIndex == -1) {
                lines.add(text.substring(lineStart));
                break;
            }

            lines.add(text.substring(lineStart, breakIndex));
            char breakCharacter = text.charAt(breakIndex);
            lastBreakWasNewline = breakCharacter == '\n';
            lineStart = breakCharacter == '\n' || breakCharacter == ' ' ? breakIndex + 1 : breakIndex;
        }

        if (lastBreakWasNewline && lineStart >= text.length()) {
            lines.add("");
        }

        return lines;
    }

}
