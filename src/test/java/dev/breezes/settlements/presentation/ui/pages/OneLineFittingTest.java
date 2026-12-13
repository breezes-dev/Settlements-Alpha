package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntBiFunction;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    /**
     * Bold letters and spaces, each wider than its regular advance above, beside the regular ellipsis.
     */
    private static final int BOLD_LETTER_WIDTH = 7;
    private static final int BOLD_SPACE_WIDTH = 5;
    private static final int REGULAR_ELLIPSIS_WIDTH = WIDTH_OF_TEXT.applyAsInt(OneLineFitting.ELLIPSIS);

    private static final ToIntBiFunction<String, String> WIDTH_OF_BOLD_TEXT_AND_REGULAR_ENDING = (keptText, ending) ->
            keptText.codePoints().map(codePoint -> codePoint == ' ' ? BOLD_SPACE_WIDTH : BOLD_LETTER_WIDTH).sum()
                    + (ending.isEmpty() ? 0 : REGULAR_ELLIPSIS_WIDTH);

    /**
     * A test measurement of one pixel per UTF-16 code unit.
     */
    private static final ToIntFunction<String> ONE_PIXEL_PER_CHARACTER = String::length;

    private static final String ORIGIN = " · as it came up";
    private static final Function<String, String> NAME_THEN_ORIGIN = name -> name + ORIGIN;
    private static final Function<String, String> ORIGIN_THEN_NAME = name -> "as it came up · " + name;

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

    @Test
    void fitToRoomInTwoParts_keepsTheLineWhole_whenItFillsTheRoomExactly() {
        // Arrange
        String line = "ab cd";
        int roomWidth = WIDTH_OF_BOLD_TEXT_AND_REGULAR_ENDING.applyAsInt(line, "");

        // Act
        OneLineFitting.FittedLine fitted = OneLineFitting.fitToRoomInTwoParts(line, roomWidth,
                WIDTH_OF_BOLD_TEXT_AND_REGULAR_ENDING);

        // Assert: a line that fits must not gain an ellipsis
        assertEquals(new OneLineFitting.FittedLine(line, ""), fitted);
    }

    @Test
    void fitToRoomInTwoParts_countsTheEllipsisAtItsOwnWeight_whenTheLineIsCut() {
        // Arrange: "abc" and the regular ellipsis fill the room, with no room for an ellipsis as wide as a bold letter
        String line = "abcd";
        int roomWidth = 3 * BOLD_LETTER_WIDTH + REGULAR_ELLIPSIS_WIDTH;

        // Act
        OneLineFitting.FittedLine fitted = OneLineFitting.fitToRoomInTwoParts(line, roomWidth,
                WIDTH_OF_BOLD_TEXT_AND_REGULAR_ENDING);

        // Assert: counting the ellipsis at bold width keeps only "ab"
        assertEquals(new OneLineFitting.FittedLine("abc", OneLineFitting.ELLIPSIS), fitted);
    }

    @Test
    void fitToRoomInTwoParts_trimsTrailingSpacesFromTheKeptText() {
        // Arrange: "ab " and the ellipsis fill the room, and "ab c" would not
        String line = "ab cd";
        int roomWidth = WIDTH_OF_BOLD_TEXT_AND_REGULAR_ENDING.applyAsInt("ab ", OneLineFitting.ELLIPSIS);

        // Act
        OneLineFitting.FittedLine fitted = OneLineFitting.fitToRoomInTwoParts(line, roomWidth,
                WIDTH_OF_BOLD_TEXT_AND_REGULAR_ENDING);

        // Assert: a kept trailing space would leave a gap before the ellipsis
        assertEquals(new OneLineFitting.FittedLine("ab", OneLineFitting.ELLIPSIS), fitted);
    }

    @Test
    void fitToRoomInTwoParts_returnsNothing_whenTheRoomIsNarrowerThanTheRegularEllipsis() {
        // Arrange
        String line = "abcd";
        int roomWidth = REGULAR_ELLIPSIS_WIDTH - 1;

        // Act
        OneLineFitting.FittedLine fitted = OneLineFitting.fitToRoomInTwoParts(line, roomWidth,
                WIDTH_OF_BOLD_TEXT_AND_REGULAR_ENDING);

        // Assert: an ellipsis drawn anyway would pass the room
        assertEquals(new OneLineFitting.FittedLine("", ""), fitted);
    }

    @Test
    void fitToRoomInTwoParts_measuresTheKeptTextAndEndingTogether_whenWidthsRoundUpOnlyInTotal() {
        // Arrange: every character advances 2.5, so a drawn line is as wide as its advances summed, rounded up
        ToIntBiFunction<String, String> widthRoundedOnce = (keptText, ending) ->
                (int) Math.ceil((keptText.length() + ending.length()) * 2.5);

        // Act
        OneLineFitting.FittedLine fitted = OneLineFitting.fitToRoomInTwoParts("abcd", 5, widthRoundedOnce);

        // Assert: adding the separately rounded widths (3 and 3) leaves no room for any kept letter
        assertEquals(new OneLineFitting.FittedLine("a", OneLineFitting.ELLIPSIS), fitted);
    }

    @Test
    void fitToRoomCuttingNameFirst_keepsTheWholeLine_whenItFits() {
        // Arrange
        int roomWidth = "Bram".length() + ORIGIN.length();

        // Act
        String line = OneLineFitting.fitToRoomCuttingNameFirst("Bram", NAME_THEN_ORIGIN, roomWidth,
                ONE_PIXEL_PER_CHARACTER);

        // Assert
        assertEquals("Bram" + ORIGIN, line);
    }

    @Test
    void fitToRoomCuttingNameFirst_cutsTheName_whileTheRestOfTheLineStays() {
        // Act
        String line = OneLineFitting.fitToRoomCuttingNameFirst("Bramble the Great", NAME_THEN_ORIGIN, 25,
                ONE_PIXEL_PER_CHARACTER);

        // Assert: Fitting the whole line would cut the origin even though shortening the name leaves room for it
        assertEquals("Bramble…" + ORIGIN, line);
    }

    @Test
    void fitToRoomCuttingNameFirst_cutsTheNameWhereTheLanguagePutsIt() {
        // Act
        String line = OneLineFitting.fitToRoomCuttingNameFirst("Bramble the Great", ORIGIN_THEN_NAME, 25,
                ONE_PIXEL_PER_CHARACTER);

        // Assert
        assertEquals("as it came up · Bramble…", line);
    }

    @Test
    void fitToRoomCuttingNameFirst_neverPassesTheRoom_whileKeepingTheRestOfTheLine() {
        for (int roomWidth = ORIGIN.length() + 1; roomWidth < "Bramble the Great".length() + ORIGIN.length();
             roomWidth++) {
            // Act
            String line = OneLineFitting.fitToRoomCuttingNameFirst("Bramble the Great", NAME_THEN_ORIGIN, roomWidth,
                    ONE_PIXEL_PER_CHARACTER);

            // Assert
            assertTrue(line.length() <= roomWidth, "Room " + roomWidth + " got " + line);
            assertTrue(line.endsWith(OneLineFitting.ELLIPSIS + ORIGIN), "Room " + roomWidth + " got " + line);
        }
    }

    @Test
    void fitToRoomCuttingNameFirst_fitsTheWholeLine_whenEvenTheEllipsisInTheNamesPlaceIsTooWide() {
        // Arrange: the room holds the origin alone, with nothing left for the ellipsis before it
        int roomWidth = ORIGIN.length();

        // Act
        String line = OneLineFitting.fitToRoomCuttingNameFirst("Bramble the Great", NAME_THEN_ORIGIN, roomWidth,
                ONE_PIXEL_PER_CHARACTER);

        // Assert
        assertEquals("Bramble the Gre…", line);
    }

    @Test
    void fitToRoomCuttingNameFirst_measuresTheBuiltLineAsOneString_whenWidthsRoundUpOnlyInTotal() {
        // Arrange: every character advances 2.5, so a drawn line is as wide as its advances summed, rounded up
        ToIntFunction<String> widthRoundedOnce = text -> (int) Math.ceil(text.length() * 2.5);

        // Act
        String line = OneLineFitting.fitToRoomCuttingNameFirst("Bra", name -> name + "!", 10, widthRoundedOnce);

        // Assert: adding the name's and the rest's separately rounded widths (8 and 3) would cut the name
        assertEquals("Bra!", line);
    }

}
