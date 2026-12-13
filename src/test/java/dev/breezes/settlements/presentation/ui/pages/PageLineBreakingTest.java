package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageLineBreakingTest {

    private static final int LETTER_WIDTH = 6;
    private static final int SPACE_WIDTH = 4;

    private static final ToIntFunction<String> WIDTH_OF_TEXT = text -> text.codePoints()
            .map(codePoint -> codePoint == ' ' ? SPACE_WIDTH : LETTER_WIDTH)
            .sum();

    private static int widthOfLetters(int letterCount) {
        return letterCount * LETTER_WIDTH;
    }

    @Test
    void breakIntoLines_keepsOneLine_whenTheTextFillsTheRoomExactly() {
        // Arrange
        String text = "ab cd";
        int roomWidth = WIDTH_OF_TEXT.applyAsInt(text);

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, roomWidth, WIDTH_OF_TEXT);

        // Assert: breaking when the width reaches the room, instead of passes it, splits a line that fits
        assertEquals(List.of(text), lines);
    }

    @Test
    void breakIntoLines_breaksAtTheLastSpaceAndDropsIt_whenOnePixelOver() {
        // Arrange
        String text = "ab cd";
        int roomWidth = WIDTH_OF_TEXT.applyAsInt(text) - 1;

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, roomWidth, WIDTH_OF_TEXT);

        // Assert: keeping the space leaves a leading or trailing space on a line
        assertEquals(List.of("ab", "cd"), lines);
    }

    @Test
    void breakIntoLines_breaksAtTheSpaceThatOverflows_whenTheSpaceIsTheFirstCharacterPastTheRoom() {
        // Arrange: "abc" fills the room exactly, and the space after it is what overflows
        String text = "abc d";

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, widthOfLetters(3), WIDTH_OF_TEXT);

        // Assert: a line carrying its overflowing space would be wider than the room once the space is drawn
        assertEquals(List.of("abc", "d"), lines);
    }

    @Test
    void breakIntoLines_breaksBeforeTheOverflowingCharacter_whenAWordIsLongerThanTheLine() {
        // Arrange
        String text = "abcdefgh";

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, widthOfLetters(3), WIDTH_OF_TEXT);

        // Assert: the cut falls inside the word, and nothing is dropped
        assertEquals(List.of("abc", "def", "gh"), lines);
    }

    @Test
    void breakIntoLines_breaksAtTheEarlierSpace_whenAWordAfterItIsLongerThanTheLine() {
        // Arrange
        String text = "a bcdefgh";

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, widthOfLetters(3), WIDTH_OF_TEXT);

        // Assert: vanilla breaks at the space first, then cuts the long word on the next line
        assertEquals(List.of("a", "bcd", "efg", "h"), lines);
    }

    @Test
    void breakIntoLines_takesOneCharacterPerLine_whenNoCharacterFitsTheRoom() {
        // Arrange
        String text = "abc";

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, 1, WIDTH_OF_TEXT);

        // Assert: refusing a too-wide first character would loop forever or drop it
        assertEquals(List.of("a", "b", "c"), lines);
    }

    @Test
    void breakIntoLines_breaksAtAForcedNewlineAndDropsIt() {
        // Arrange
        String text = "ab\ncd";

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, widthOfLetters(10), WIDTH_OF_TEXT);

        // Assert
        assertEquals(List.of("ab", "cd"), lines);
    }

    @Test
    void breakIntoLines_leavesAnEmptyLine_whenNewlinesFollowEachOther() {
        // Arrange
        String text = "a\n\nb";

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, widthOfLetters(10), WIDTH_OF_TEXT);

        // Assert: collapsing them would remove the blank line a writer asked for
        assertEquals(List.of("a", "", "b"), lines);
    }

    @Test
    void breakIntoLines_leavesAFinalEmptyLine_whenTheTextEndsWithANewline() {
        // Arrange
        String text = "a\n";

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines(text, widthOfLetters(10), WIDTH_OF_TEXT);

        // Assert: Font.split ends a text that finishes on a newline with an empty line
        assertEquals(List.of("a", ""), lines);
    }

    @Test
    void breakIntoLines_measuresTheLineSoFarAsAWhole_whenWidthsRoundUpOnlyInTotal() {
        // Arrange: each letter advances 2.5, so a string is as wide as its advances summed, rounded up
        ToIntFunction<String> halfPixelWidth = text -> (int) Math.ceil(text.length() * 2.5);

        // Act
        List<String> lines = PageLineBreaking.breakIntoLines("abcd", 5, halfPixelWidth);

        // Assert: summing each letter's own rounded-up width (3) would break after every letter
        assertEquals(List.of("ab", "cd"), lines);
    }

    @Test
    void breakIntoLines_returnsNoLines_whenTheTextIsEmpty() {
        // Act
        List<String> lines = PageLineBreaking.breakIntoLines("", widthOfLetters(10), WIDTH_OF_TEXT);

        // Assert
        assertTrue(lines.isEmpty());
    }

    @Test
    void clampToLines_takesOnlyTheLinesItUses_whenTheTextWrapsToFewerThanTheDeclaredLines() {
        // Arrange
        String text = "ab cd";

        // Act
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(text, widthOfLetters(3), 4, WIDTH_OF_TEXT);

        // Assert: padding to the declared lines would reserve rows the text does not use
        assertEquals(List.of("ab", "cd"), clamped.lines());
        assertFalse(clamped.cut());
    }

    @Test
    void clampToLines_leavesTheTextUncut_whenItWrapsToExactlyTheDeclaredLines() {
        // Arrange
        String text = "ab cd";

        // Act
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(text, widthOfLetters(3), 2, WIDTH_OF_TEXT);

        // Assert: cutting at the declared count instead of past it would add an ellipsis to text that is all shown
        assertEquals(List.of("ab", "cd"), clamped.lines());
        assertFalse(clamped.cut());
    }

    @Test
    void clampToLines_endsTheLastLineWithAnEllipsis_whenTheTextWrapsToOneLineMore() {
        // Arrange
        String text = "ab cd ef";

        // Act
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(text, widthOfLetters(3), 2, WIDTH_OF_TEXT);

        // Assert: the third line is dropped, and the second says that it was
        assertEquals(List.of("ab", "cd" + OneLineFitting.ELLIPSIS), clamped.lines());
        assertTrue(clamped.cut());
    }

    @Test
    void clampToLines_holdsMoreThanTheWrappedLastLine_whenTheRestFitsMoreOfTheRoom() {
        // Arrange: wrapped, the first line is only "ab", because "cdefg" overflows beside it
        String text = "ab cdefgh";

        // Act
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(text, widthOfLetters(5), 1, WIDTH_OF_TEXT);

        // Assert: fitting only the wrapped line would draw "ab" and leave the room unused
        assertEquals(List.of("ab c" + OneLineFitting.ELLIPSIS), clamped.lines());
        assertTrue(clamped.cut());
    }

    @Test
    void clampToLines_cutsInsideTheWord_whenAWordIsWiderThanTheWrapWidth() {
        // Arrange
        String text = "abcdefgh";

        // Act
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(text, widthOfLetters(3), 2, WIDTH_OF_TEXT);

        // Assert
        assertEquals(List.of("abc", "de" + OneLineFitting.ELLIPSIS), clamped.lines());
        assertTrue(clamped.cut());
    }

    @Test
    void clampToLines_drawsANewlineInTheRestAsASpace_whenTheRestFitsOnTheLine() {
        // Arrange
        String text = "ab\ncd\nef";

        // Act
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(text, widthOfLetters(10), 2, WIDTH_OF_TEXT);

        // Assert: nothing is hidden, so the text counts as uncut, and a newline left in the line would draw as a glyph
        assertEquals(List.of("ab", "cd ef"), clamped.lines());
        assertFalse(clamped.cut());
    }

    @Test
    void clampToLines_returnsNoLines_whenTheTextIsEmpty() {
        // Act
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines("", widthOfLetters(3), 2, WIDTH_OF_TEXT);

        // Assert
        assertTrue(clamped.lines().isEmpty());
        assertFalse(clamped.cut());
    }

    @Test
    void clampToLines_rejectsAnEmptyLineBudget() {
        // Act and assert: a budget of zero has no last line to hold the rest
        assertThrows(IllegalArgumentException.class,
                () -> PageLineBreaking.clampToLines("ab", widthOfLetters(3), 0, WIDTH_OF_TEXT));
    }

}
