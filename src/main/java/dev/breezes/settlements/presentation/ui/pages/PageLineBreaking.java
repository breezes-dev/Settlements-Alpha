package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.Validate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Line wrapping for plain page text.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageLineBreaking {

    /**
     * Text clamped to a number of lines.
     *
     * @param lines the lines to draw, in text order
     * @param cut   whether the last line leaves out part of the text
     */
    public record ClampedLines(List<String> lines, boolean cut) {

        public ClampedLines {
            lines = List.copyOf(lines);
        }

    }

    /**
     * Where a wrapped line lies in the original text, from its first character to the one after its last.
     */
    private record LineSpan(int start, int end) {
    }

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
        List<String> lines = new ArrayList<>();
        for (LineSpan span : findLineSpans(text, maxWidth, widthOfText)) {
            lines.add(text.substring(span.start(), span.end()));
        }
        return lines;
    }

    /**
     * Wraps text as {@link #breakIntoLines} does and keeps at most the given number of lines. When the text wraps to
     * more, the last kept line is the rest of the text from that line's start, fitted to the width by
     * {@link OneLineFitting#fitToRoom}, so it can hold more than its wrapped line did. Each newline in that rest is
     * drawn as a space.
     * <p>
     * The text counts as cut only when that fit leaves out part of the rest.
     *
     * @param text        the text to clamp
     * @param maxWidth    the wrap threshold and the fitting room, with values below 1 treated as 1
     * @param maxLines    the most lines to keep
     * @param widthOfText a function that measures the rendered width of each supplied string
     * @return the lines to draw, or no lines for empty text
     * @throws IllegalArgumentException if maxLines is below 1
     */
    public static ClampedLines clampToLines(String text, int maxWidth, int maxLines,
                                            ToIntFunction<String> widthOfText) {
        Validate.isTrue(maxLines >= 1, "maxLines must be at least 1, was %d", maxLines);
        List<LineSpan> spans = findLineSpans(text, maxWidth, widthOfText);
        List<String> lines = new ArrayList<>();
        for (LineSpan span : spans.subList(0, Math.min(spans.size(), maxLines))) {
            lines.add(text.substring(span.start(), span.end()));
        }
        if (spans.size() <= maxLines) {
            return new ClampedLines(lines, false);
        }

        String restOfText = text.substring(spans.get(maxLines - 1).start()).replace('\n', ' ');
        String lastLine = OneLineFitting.fitToRoom(restOfText, Math.max(maxWidth, 1), widthOfText);
        lines.set(maxLines - 1, lastLine);
        return new ClampedLines(lines, !lastLine.equals(restOfText));
    }

    private static List<LineSpan> findLineSpans(String text, int maxWidth, ToIntFunction<String> widthOfText) {
        int roomWidth = Math.max(maxWidth, 1);
        List<LineSpan> spans = new ArrayList<>();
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
                spans.add(new LineSpan(lineStart, text.length()));
                break;
            }

            spans.add(new LineSpan(lineStart, breakIndex));
            char breakCharacter = text.charAt(breakIndex);
            lastBreakWasNewline = breakCharacter == '\n';
            lineStart = breakCharacter == '\n' || breakCharacter == ' ' ? breakIndex + 1 : breakIndex;
        }

        if (lastBreakWasNewline && lineStart >= text.length()) {
            spans.add(new LineSpan(text.length(), text.length()));
        }

        return spans;
    }

}
