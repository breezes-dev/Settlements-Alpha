package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageTableRowLayoutTest {

    /**
     * A time far narrower than the row, so the name keeps room beside it.
     */
    private static final int TIME_WIDTH = 25;

    private static PageTableRowLayout layoutOf(int secondTextLineCount, boolean hasTime, boolean hasMark) {
        return PageTableRowLayout.builder()
                .secondTextLineCount(secondTextLineCount)
                .hasTime(hasTime)
                .timeWidth(TIME_WIDTH)
                .hasMark(hasMark)
                .build();
    }

    @Test
    void of_sitsTheFirstLineWithinTheIconsHeight_whenThereIsNoSecondText() {
        PageTableRowLayout layout = layoutOf(0, true, true);

        assertTrue(layout.firstLineTop() >= layout.iconTop());
        assertTrue(layout.firstLineTop() + PageTextBlock.ROW_HEIGHT <= layout.iconTop() + PageItemIconNode.SIZE);
    }

    @Test
    void of_centersTheIconInTheRow_withAnOddPixelBelow() {
        for (int lineCount = 0; lineCount <= PageTableRowLayout.MAXIMUM_SECOND_TEXT_LINES; lineCount++) {
            PageTableRowLayout layout = layoutOf(lineCount, true, true);

            int spaceAbove = layout.iconTop();
            int spaceBelow = layout.height() - (layout.iconTop() + PageItemIconNode.SIZE);
            assertTrue(spaceAbove >= 0, "Line count " + lineCount);
            assertTrue(spaceBelow - spaceAbove == 0 || spaceBelow - spaceAbove == 1, "Line count " + lineCount);
        }
    }

    @Test
    void of_startsTheSecondTextBelowTheFirstLine_andHoldsEveryLineInsideTheRow() {
        for (int lineCount = 1; lineCount <= PageTableRowLayout.MAXIMUM_SECOND_TEXT_LINES; lineCount++) {
            PageTableRowLayout layout = layoutOf(lineCount, true, true);

            assertEquals(layout.firstLineTop() + PageTextBlock.ROW_HEIGHT, layout.secondTextTop(),
                    "Line count " + lineCount);
            assertTrue(layout.secondTextTop() + lineCount * PageTextBlock.ROW_HEIGHT <= layout.height(),
                    "Line count " + lineCount);
        }
    }

    @Test
    void of_runsTheNameToTheContentEdge_whenThereIsNoTime() {
        PageTableRowLayout layout = layoutOf(0, false, false);

        assertEquals(PageColumn.ROW_CONTENT_RIGHT, PageTableRowLayout.NAME_LEFT + layout.nameRoom());
    }

    @Test
    void of_endsTheTimeAtTheContentEdge() {
        PageTableRowLayout layout = layoutOf(0, true, true);

        assertEquals(PageColumn.ROW_CONTENT_RIGHT, layout.timeLeft() + TIME_WIDTH);
    }

    @Test
    void of_startsTheStatusAtTheTime_andEndsTheNameBeforeIt_whenThereIsNoMark() {
        PageTableRowLayout layout = layoutOf(0, true, false);

        assertEquals(layout.timeLeft(), layout.statusLeft());
        assertTrue(PageTableRowLayout.NAME_LEFT + layout.nameRoom() < layout.statusLeft());
    }

    @Test
    void of_placesTheMarkBetweenTheNameAndTheTime_withAGapOnEitherSide() {
        PageTableRowLayout layout = layoutOf(0, true, true);

        assertTrue(PageTableRowLayout.NAME_LEFT + layout.nameRoom() < layout.statusLeft());
        assertTrue(layout.statusLeft() + PageStatusMark.SIZE < layout.timeLeft());
    }

    @Test
    void of_keepsTheRowsHeight_whateverTheTimeAndMark() {
        assertEquals(layoutOf(1, false, false).height(), layoutOf(1, true, true).height());
    }

    @Test
    void of_rejectsAMarkWithNoTime() {
        assertThrows(IllegalArgumentException.class, () -> layoutOf(0, false, true));
    }

    @Test
    void of_rejectsMoreSecondTextLinesThanTheClamp() {
        assertThrows(IllegalArgumentException.class,
                () -> layoutOf(PageTableRowLayout.MAXIMUM_SECOND_TEXT_LINES + 1, true, true));
    }

    @Test
    void of_rejectsANegativeSecondTextLineCount() {
        assertThrows(IllegalArgumentException.class, () -> layoutOf(-1, true, true));
    }

    @Test
    void secondTextRoom_staysInsideTheRowListsContentLimit() {
        assertTrue(PageTableRowLayout.NAME_LEFT + PageTableRowLayout.SECOND_TEXT_ROOM
                <= PageScrollThumb.CONTENT_RIGHT_LIMIT);
    }

}
