package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageTextBlockTest {

    private static final int LETTER_WIDTH = 6;
    private static final int SPACE_WIDTH = 4;

    /**
     * Room for one three-letter word per row, whether the block fits or scrolls and wraps narrower.
     */
    private static final int WRAP_WIDTH = 3 * LETTER_WIDTH + PageTextBlock.SCROLLING_WRAP_NARROWING;

    private static final ToIntFunction<String> WIDTH_OF_TEXT = text -> text.codePoints()
            .map(codePoint -> codePoint == ' ' ? SPACE_WIDTH : LETTER_WIDTH)
            .sum();

    /**
     * Text one pixel wide per character, so a row of WRAP_WIDTH characters fills the wrap width exactly.
     */
    private static final ToIntFunction<String> ONE_PIXEL_PER_CHARACTER = String::length;

    /**
     * A window with full rows between its two fades, and text that runs past it at both ends once scrolled by 2.
     */
    private static final int FADED_WINDOW_LINES = 2 * PageTextBlock.FADE_ROW_COUNT + 2;
    private static final int FADED_WINDOW_TEXT_ROWS = FADED_WINDOW_LINES + 4;

    /**
     * Text that wraps to exactly the given number of rows at the wrap width: one three-letter word per row, each of a
     * different letter, so a row's text tells which row it is.
     */
    private static String rowsOfWords(int rowCount) {
        return IntStream.range(0, rowCount)
                .mapToObj(row -> String.valueOf((char) ('a' + row)).repeat(3))
                .collect(Collectors.joining(" "));
    }

    /**
     * Asserts that the rows from a cut edge inward brighten row by row through the fade, and that the first row past it
     * is at full alpha.
     *
     * @param cutRow     the visible row at the cut edge
     * @param inwardStep 1 from the top edge, -1 from the bottom edge
     */
    private static void assertFadesInwardFrom(PageTextBlock block, int cutRow, int inwardStep) {
        for (int fadeRow = 0; fadeRow < PageTextBlock.FADE_ROW_COUNT; fadeRow++) {
            int row = cutRow + fadeRow * inwardStep;
            assertTrue(block.getVisibleRowAlphaFraction(row) < block.getVisibleRowAlphaFraction(row + inwardStep),
                    "Row " + row + " is no fainter than the row inward of it");
        }
        int firstFullRow = cutRow + PageTextBlock.FADE_ROW_COUNT * inwardStep;
        assertEquals(1.0F, block.getVisibleRowAlphaFraction(firstFullRow), "Row " + firstFullRow + " past the fade");
    }

    private static PageTextBlock blockOfRows(int rowCount, int declaredLines) {
        return PageTextBlock.layOut(List.of(new PageParagraph(rowsOfWords(rowCount), PageInks.PRIMARY)),
                declaredLines, WRAP_WIDTH, false, WIDTH_OF_TEXT);
    }

    private static PageTextBlock scrolledTo(PageTextBlock block, int scrollOffset) {
        block.scrollBy(scrollOffset);
        return block;
    }

    private static int alphaByteOf(int argb) {
        return argb >>> 24;
    }

    @Test
    void layOut_holdsOnlyTheRowsItUses_whenTheTextWrapsToFewerThanTheDeclaredLines() {
        // Arrange / Act
        PageTextBlock block = blockOfRows(2, 5);

        // Assert: holding the declared height would leave a gap that whatever follows should have moved up into
        assertEquals(2, block.getVisibleRowCount());
        assertEquals(2 * PageTextBlock.ROW_HEIGHT, block.getHeightInPixels());
        assertFalse(block.isScrollable());
    }

    @Test
    void layOut_doesNotScroll_whenTheTextWrapsToExactlyTheDeclaredLines() {
        // Arrange / Act
        PageTextBlock block = blockOfRows(5, 5);

        // Assert: scrolling on an exact fit would hide nothing yet show a thumb
        assertEquals(5, block.getVisibleRowCount());
        assertFalse(block.isScrollable());
        assertEquals(0, block.getMaximumScrollOffset());
        assertEquals(0, block.getThumbHeight());
    }

    @Test
    void layOut_holdsTheDeclaredHeightAndScrolls_whenTheTextWrapsToOneLineOver() {
        // Arrange / Act
        PageTextBlock block = blockOfRows(6, 5);

        // Assert
        assertEquals(5, block.getVisibleRowCount());
        assertEquals(5 * PageTextBlock.ROW_HEIGHT, block.getHeightInPixels());
        assertTrue(block.isScrollable());
        assertEquals(1, block.getMaximumScrollOffset());
    }

    @Test
    void layOut_wrapsNarrowerToClearTheThumb_onlyWhenTheTextOverflowsTheDeclaredLines() {
        // Arrange: a full-width word exposes premature narrowing, and two such rows force scrolling
        String wordFillingTheWrapWidth = "a".repeat(WRAP_WIDTH);
        List<PageParagraph> oneWord = List.of(new PageParagraph(wordFillingTheWrapWidth, PageInks.PRIMARY));
        List<PageParagraph> twoWords = List.of(new PageParagraph(
                wordFillingTheWrapWidth + "\n" + wordFillingTheWrapWidth, PageInks.PRIMARY));

        // Act
        PageTextBlock fits = PageTextBlock.layOut(oneWord, 1, WRAP_WIDTH, false, ONE_PIXEL_PER_CHARACTER);
        PageTextBlock overflows = PageTextBlock.layOut(twoWords, 1, WRAP_WIDTH, false, ONE_PIXEL_PER_CHARACTER);

        // Assert: narrowing too early forces scrolling, while full-width scrolling leaves text under the thumb
        assertFalse(fits.isScrollable());
        assertEquals(wordFillingTheWrapWidth, fits.getVisibleRowText(0));
        assertTrue(overflows.isScrollable());
        for (int scrollOffset = 0; scrollOffset <= overflows.getMaximumScrollOffset(); scrollOffset++) {
            overflows.scrollBy(scrollOffset - overflows.getScrollOffset());
            assertTrue(overflows.getVisibleRowText(0).length() <= WRAP_WIDTH - PageTextBlock.SCROLLING_WRAP_NARROWING,
                    "Row " + scrollOffset + " runs past the narrower wrap");
        }
    }

    @Test
    void layOut_countsTheBlankRowBetweenParagraphsAgainstTheDeclaredLines() {
        // Arrange: two one-row paragraphs make three rows
        List<PageParagraph> paragraphs = List.of(new PageParagraph("aaa", PageInks.PRIMARY),
                new PageParagraph("bbb", PageInks.SECONDARY));

        // Act
        PageTextBlock fits = PageTextBlock.layOut(paragraphs, 3, WRAP_WIDTH, false, WIDTH_OF_TEXT);
        PageTextBlock overflows = PageTextBlock.layOut(paragraphs, 2, WRAP_WIDTH, false, WIDTH_OF_TEXT);

        // Assert: leaving the blank row out of the count makes the second block hold both paragraphs
        assertEquals(3, fits.getVisibleRowCount());
        assertFalse(fits.isScrollable());
        assertTrue(overflows.isScrollable());
    }

    @Test
    void layOut_separatesParagraphsByABlankRow_eachInItsOwnInk() {
        // Arrange
        List<PageParagraph> paragraphs = List.of(new PageParagraph("aaa", PageInks.PRIMARY),
                new PageParagraph("bbb", PageInks.SECONDARY));

        // Act
        PageTextBlock block = PageTextBlock.layOut(paragraphs, 6, WRAP_WIDTH, false, WIDTH_OF_TEXT);

        // Assert
        assertEquals("aaa", block.getVisibleRowText(0));
        assertEquals("", block.getVisibleRowText(1));
        assertEquals("bbb", block.getVisibleRowText(2));
        assertEquals(PageInks.PRIMARY, block.getVisibleRowColor(0));
        assertEquals(PageInks.SECONDARY, block.getVisibleRowColor(2));
    }

    @Test
    void layOut_addsNeitherRowsNorBlankRows_forAnEmptyParagraph() {
        // Arrange
        List<PageParagraph> paragraphs = List.of(new PageParagraph("", PageInks.PRIMARY),
                new PageParagraph("aaa", PageInks.PRIMARY),
                new PageParagraph("", PageInks.SECONDARY));

        // Act
        PageTextBlock block = PageTextBlock.layOut(paragraphs, 6, WRAP_WIDTH, false, WIDTH_OF_TEXT);

        // Assert
        assertEquals(1, block.getVisibleRowCount());
    }

    @Test
    void layOut_startsANewRow_atAForcedNewline() {
        // Arrange
        List<PageParagraph> paragraphs = List.of(new PageParagraph("a\nb", PageInks.PRIMARY));

        // Act
        PageTextBlock block = PageTextBlock.layOut(paragraphs, 6, WRAP_WIDTH, false, WIDTH_OF_TEXT);

        // Assert: the short words would otherwise share one row
        assertEquals(2, block.getVisibleRowCount());
        assertEquals("a", block.getVisibleRowText(0));
        assertEquals("b", block.getVisibleRowText(1));
    }

    @Test
    void layOut_centersEachRowWithinTheWrapWidth_whenCenteredOnLines() {
        // Arrange: one full row and one of a single letter
        List<PageParagraph> paragraphs = List.of(new PageParagraph("a".repeat(WRAP_WIDTH) + "\nb", PageInks.PRIMARY));

        // Act
        PageTextBlock centered = PageTextBlock.layOut(paragraphs, 6, WRAP_WIDTH, true, ONE_PIXEL_PER_CHARACTER);
        PageTextBlock leftAligned = PageTextBlock.layOut(paragraphs, 6, WRAP_WIDTH, false, ONE_PIXEL_PER_CHARACTER);

        // Assert: the full row stays at the edge, and the short one is pushed in by half the room it leaves
        assertEquals(0, centered.getVisibleRowOffsetX(0));
        assertEquals((WRAP_WIDTH - 1) / 2, centered.getVisibleRowOffsetX(1));
        assertEquals(0, leftAligned.getVisibleRowOffsetX(1));
    }

    @Test
    void getTopToCenterIn_splitsTheRoomLeftOverEvenly_withTheExtraPixelBelow() {
        // Arrange
        PageTextBlock block = blockOfRows(2, 6);
        int regionHeight = block.getHeightInPixels() + 7;

        // Act
        int top = block.getTopToCenterIn(regionHeight);

        // Assert: the room above is the room below, or one px less
        int roomBelow = regionHeight - block.getHeightInPixels() - top;
        assertTrue(roomBelow - top == 0 || roomBelow - top == 1);
    }

    @Test
    void getTopToCenterIn_usesTheDeclaredHeight_whenTheBlockScrolls() {
        // Arrange
        PageTextBlock block = blockOfRows(9, 4);
        int regionHeight = block.getHeightInPixels();

        // Act
        int top = block.getTopToCenterIn(regionHeight);

        // Assert: centering on the full text height would push the block above its region
        assertEquals(0, top);
    }

    @Test
    void scrollBy_stopsAtTheTop_whenScrollingUpFromTheFirstRow() {
        // Arrange
        PageTextBlock block = blockOfRows(8, 5);

        // Act
        boolean moved = block.scrollBy(-1);

        // Assert
        assertFalse(moved);
        assertEquals(0, block.getScrollOffset());
    }

    @Test
    void scrollBy_stopsAtTheLastRowThatLeavesTheWindowFull_whenScrollingPastTheEnd() {
        // Arrange
        PageTextBlock block = blockOfRows(8, 5);

        // Act
        boolean moved = block.scrollBy(100);
        boolean movedAgain = block.scrollBy(1);

        // Assert: the window must never show rows past the text
        assertTrue(moved);
        assertFalse(movedAgain);
        assertEquals(3, block.getScrollOffset());
        assertEquals("hhh", block.getVisibleRowText(block.getVisibleRowCount() - 1));
    }

    @Test
    void scrollBy_movesOneRowPerStep_andShowsLaterText() {
        // Arrange
        PageTextBlock block = blockOfRows(8, 5);

        // Act
        block.scrollBy(1);

        // Assert
        assertEquals(1, block.getScrollOffset());
        assertEquals("bbb", block.getVisibleRowText(0));
    }

    @Test
    void scrollBy_doesNothing_whenTheBlockDoesNotScroll() {
        // Arrange
        PageTextBlock block = blockOfRows(3, 5);

        // Act
        boolean moved = block.scrollBy(1);

        // Assert
        assertFalse(moved);
        assertEquals(0, block.getScrollOffset());
    }

    @Test
    void getVisibleRowAlphaFraction_fadesOnlyTheBottomEdge_atTheTopOfTheRange() {
        // Arrange
        PageTextBlock block = blockOfRows(FADED_WINDOW_TEXT_ROWS, FADED_WINDOW_LINES);
        int last = block.getVisibleRowCount() - 1;

        // Act / Assert: the top rows are untouched, and the bottom ones fade toward the cut row
        for (int row = 0; row <= last - PageTextBlock.FADE_ROW_COUNT; row++) {
            assertEquals(1.0F, block.getVisibleRowAlphaFraction(row));
        }
        assertFadesInwardFrom(block, last, -1);
    }

    @Test
    void getVisibleRowAlphaFraction_fadesBothEdges_inTheMiddleOfTheRange() {
        // Arrange
        PageTextBlock block = scrolledTo(blockOfRows(FADED_WINDOW_TEXT_ROWS, FADED_WINDOW_LINES), 2);
        int last = block.getVisibleRowCount() - 1;

        // Act / Assert
        assertFadesInwardFrom(block, 0, 1);
        assertFadesInwardFrom(block, last, -1);
    }

    @Test
    void getVisibleRowAlphaFraction_fadesOnlyTheTopEdge_atTheBottomOfTheRange() {
        // Arrange
        PageTextBlock block = scrolledTo(blockOfRows(FADED_WINDOW_TEXT_ROWS, FADED_WINDOW_LINES), 100);
        int last = block.getVisibleRowCount() - 1;

        // Act / Assert: the last row is the text's own end, not a cut
        assertFadesInwardFrom(block, 0, 1);
        for (int row = PageTextBlock.FADE_ROW_COUNT; row <= last; row++) {
            assertEquals(1.0F, block.getVisibleRowAlphaFraction(row));
        }
    }

    @Test
    void getVisibleRowAlphaFraction_isFullEverywhere_whenTheBlockDoesNotScroll() {
        // Arrange
        PageTextBlock block = blockOfRows(5, 5);

        // Act / Assert: a fade here would dim text that is not cut
        for (int row = 0; row < block.getVisibleRowCount(); row++) {
            assertEquals(1.0F, block.getVisibleRowAlphaFraction(row));
        }
    }

    @Test
    void getVisibleRowAlphaFraction_takesTheLesserFade_whenABlockShorterThanTheFadesIsCutAtBothEdges() {
        // Arrange: a window as tall as the fade over two more rows of text, scrolled to the middle, so every row is in
        // reach of both cuts
        int windowLines = PageTextBlock.FADE_ROW_COUNT;
        int textRows = windowLines + 2;
        PageTextBlock cutAtBothEdges = scrolledTo(blockOfRows(textRows, windowLines), 1);
        PageTextBlock cutAtTheTopOnly = scrolledTo(blockOfRows(textRows, windowLines), 2);
        PageTextBlock cutAtTheBottomOnly = blockOfRows(textRows, windowLines);
        int last = cutAtBothEdges.getVisibleRowCount() - 1;

        // Act / Assert: each cut row stays as faint as a cut row, where the brighter fade of the far edge would lift it
        assertEquals(cutAtTheTopOnly.getVisibleRowAlphaFraction(0), cutAtBothEdges.getVisibleRowAlphaFraction(0));
        assertEquals(cutAtTheBottomOnly.getVisibleRowAlphaFraction(last),
                cutAtBothEdges.getVisibleRowAlphaFraction(last));
    }

    @Test
    void getVisibleRowColor_keepsTheInkAndStaysAboveTheHonoredAlphaFloor_whenFaded() {
        // Arrange
        PageTextBlock block = scrolledTo(blockOfRows(FADED_WINDOW_TEXT_ROWS, FADED_WINDOW_LINES), 2);

        // Act
        int cutRowColor = block.getVisibleRowColor(0);
        int fullRowColor = block.getVisibleRowColor(PageTextBlock.FADE_ROW_COUNT);

        // Assert: an alpha byte under 4 would flash back to opaque
        assertEquals(PageInks.PRIMARY, fullRowColor);
        assertEquals(PageInks.PRIMARY & 0x00FFFFFF, cutRowColor & 0x00FFFFFF);
        assertTrue(alphaByteOf(cutRowColor) >= 4);
        assertTrue(alphaByteOf(cutRowColor) < alphaByteOf(fullRowColor));
    }

    @Test
    void getVisibleRowColor_clampsToTheHonoredAlphaFloor_whenTheInkIsAlreadyNearlyTransparent() {
        // Arrange: an ink so faint that scaling it by any fade rounds to zero
        int nearlyTransparentInk = 0x03112233;
        List<PageParagraph> paragraphs = List.of(new PageParagraph(rowsOfWords(12), nearlyTransparentInk));
        PageTextBlock block = PageTextBlock.layOut(paragraphs, 8, WRAP_WIDTH, false, WIDTH_OF_TEXT);
        block.scrollBy(2);

        // Act
        int cutRowColor = block.getVisibleRowColor(0);

        // Assert
        assertTrue(alphaByteOf(cutRowColor) >= 4);
    }

    @Test
    void getThumbHeight_isZero_whenTheBlockDoesNotScroll() {
        // Arrange / Act
        PageTextBlock block = blockOfRows(3, 5);

        // Assert
        assertEquals(0, block.getThumbHeight());
        assertEquals(0, block.getThumbTop());
    }

    @Test
    void getThumb_staysInsideTheBlock_atEveryScrollPosition() {
        // Arrange
        PageTextBlock block = blockOfRows(12, 5);

        // Act / Assert
        for (int offset = 0; offset <= block.getMaximumScrollOffset(); offset++) {
            block.scrollBy(offset - block.getScrollOffset());
            assertTrue(block.getThumbTop() >= 0);
            assertTrue(block.getThumbTop() + block.getThumbHeight() <= block.getHeightInPixels());
        }
    }

    @Test
    void getThumbTop_movesDownWithTheScroll_fromTheTopEdgeToTheBottomEdge() {
        // Arrange
        PageTextBlock block = blockOfRows(12, 5);

        // Act
        int previousTop = block.getThumbTop();
        int topAtStart = previousTop;
        for (int step = 0; step < block.getMaximumScrollOffset(); step++) {
            block.scrollBy(1);
            // Assert: a thumb that stalls, or jumps straight to the bottom, would not track the text
            assertTrue(block.getThumbTop() > previousTop);
            previousTop = block.getThumbTop();
        }

        // Assert
        assertEquals(0, topAtStart);
        assertEquals(block.getHeightInPixels(), block.getThumbTop() + block.getThumbHeight());
    }

    @Test
    void getThumbHeight_isShorterForMoreText_andNeverTallerThanTheBlock() {
        // Arrange: both shares of the window stay well above any thumb minimum
        PageTextBlock shorterText = blockOfRows(10, 5);
        PageTextBlock longerText = blockOfRows(12, 5);

        // Assert: the thumb shows the share of the text in view, which a thumb of one fixed height would not
        assertTrue(longerText.getThumbHeight() < shorterText.getThumbHeight());
        assertTrue(shorterText.getThumbHeight() <= shorterText.getHeightInPixels());
    }

    @Test
    void scrollBy_clampsToTheEnd_whenAHugeStepWouldOverflow() {
        // Arrange
        PageTextBlock block = scrolledTo(blockOfRows(8, 5), 1);

        // Act
        block.scrollBy(Integer.MAX_VALUE);

        // Assert: an overflowing sum would wrap negative and land at the top
        assertEquals(block.getMaximumScrollOffset(), block.getScrollOffset());
    }

    @Test
    void getTopToCenterIn_isNegative_whenTheBlockIsTallerThanTheRegion() {
        // Arrange
        PageTextBlock block = blockOfRows(1, 1);

        // Act
        int top = block.getTopToCenterIn(block.getHeightInPixels() - 1);

        // Assert: rounding toward zero would place the block flush with the region's top instead
        assertTrue(top < 0);
    }

    @Test
    void getThumbHeight_staysWithinASingleRowBlock_whenTheBlockIsOneRowTall() {
        // Arrange: a block of one declared line over many rows is as short as a block gets
        PageTextBlock block = blockOfRows(12, 1);

        // Act / Assert: a thumb taller than its block would draw outside it
        assertTrue(block.getThumbHeight() <= block.getHeightInPixels());
        assertTrue(block.getThumbHeight() > 0);
    }

}
