package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

}
