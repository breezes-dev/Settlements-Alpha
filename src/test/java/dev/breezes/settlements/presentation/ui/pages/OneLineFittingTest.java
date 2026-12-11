package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OneLineFittingTest {

    /**
     * A fixed width per character, summed as Font.width sums glyph advances.
     */
    private static final Map<Integer, Integer> ADVANCE_BY_CODE_POINT = Map.of(
            (int) 'a', 6,
            (int) 'b', 6,
            (int) 'c', 6,
            (int) 'd', 6,
            (int) ' ', 4,
            OneLineFitting.ELLIPSIS.codePointAt(0), 5);

    private static final ToIntFunction<String> WIDTH_OF_TEXT = text -> text.codePoints()
            .map(codePoint -> ADVANCE_BY_CODE_POINT.get(codePoint))
            .sum();

    @Test
    void fitToRoom_keepsTheLine_whenItFillsTheRoomExactly() {
        // Arrange
        String line = "ab cd";
        int roomWidth = WIDTH_OF_TEXT.applyAsInt(line);

        // Act
        String fitted = OneLineFitting.fitToRoom(line, roomWidth, WIDTH_OF_TEXT);

        // Assert: comparing with less-than instead of at-most would cut a line that fits
        assertEquals(line, fitted);
    }

    @Test
    void fitToRoom_cutsToTheLongestPrefixThatFitsWithTheEllipsis_whenOnePixelOver() {
        // Arrange: "abc…" is exactly one pixel narrower than "abcd", so it fits the room
        String line = "abcd";
        int roomWidth = WIDTH_OF_TEXT.applyAsInt(line) - 1;

        // Act
        String fitted = OneLineFitting.fitToRoom(line, roomWidth, WIDTH_OF_TEXT);

        // Assert: stopping one character early, or measuring the prefix without its ellipsis, gives another cut
        assertEquals("abc" + OneLineFitting.ELLIPSIS, fitted);
    }

    @Test
    void fitToRoom_trimsTrailingSpacesBeforeTheEllipsis() {
        // Arrange: "ab …" fits the room, and so does "ab…", but "ab c…" does not
        String line = "ab cd";
        int roomWidth = WIDTH_OF_TEXT.applyAsInt("ab " + OneLineFitting.ELLIPSIS);

        // Act
        String fitted = OneLineFitting.fitToRoom(line, roomWidth, WIDTH_OF_TEXT);

        // Assert: appending the ellipsis to the untrimmed prefix leaves a space before it
        assertEquals("ab" + OneLineFitting.ELLIPSIS, fitted);
    }

    @Test
    void fitToRoom_returnsTheEllipsisAlone_whenNoCharacterFitsBesideIt() {
        // Arrange: room for the ellipsis, and for less than one character more
        String line = "abcd";
        int roomWidth = WIDTH_OF_TEXT.applyAsInt("a" + OneLineFitting.ELLIPSIS) - 1;

        // Act
        String fitted = OneLineFitting.fitToRoom(line, roomWidth, WIDTH_OF_TEXT);

        // Assert: falling back to the uncut line, or to nothing, would hide that the line was cut
        assertEquals(OneLineFitting.ELLIPSIS, fitted);
    }

    @Test
    void fitToRoom_returnsEmpty_whenTheRoomIsNarrowerThanTheEllipsis() {
        // Arrange
        String line = "abcd";
        int roomWidth = WIDTH_OF_TEXT.applyAsInt(OneLineFitting.ELLIPSIS) - 1;

        // Act
        String fitted = OneLineFitting.fitToRoom(line, roomWidth, WIDTH_OF_TEXT);

        // Assert: returning the ellipsis anyway would draw past the room
        assertEquals("", fitted);
    }

}
