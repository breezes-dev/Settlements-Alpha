package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageRowListTest {

    private static final int VIEWPORT_HEIGHT = 40;

    /**
     * The most viewport height left beneath the shown rows that still shows no peek, in page pixels.
     */
    private static final int THIN_SLIVER = 3;

    private static PageRowList.PageRowListBuilder rowsOfHeights(int... heights) {
        List<String> keys = IntStream.range(0, heights.length)
                .mapToObj(row -> "row" + row)
                .toList();
        return PageRowList.builder()
                .viewportHeight(VIEWPORT_HEIGHT)
                .keys(keys)
                .rowHeights(heights);
    }

    private static PageRowList rowsWithKeys(List<String> keys, int initialFirstRow) {
        int[] heights = new int[keys.size()];
        Arrays.fill(heights, 10);
        return PageRowList.builder()
                .viewportHeight(VIEWPORT_HEIGHT)
                .keys(keys)
                .rowHeights(heights)
                .initialFirstRow(initialFirstRow)
                .build();
    }

    @Test
    void getLastStart_isTheSmallestIndexFromWhichEveryRemainingRowFits_withMixedHeights() {
        // From index 2 the rows are 10 + 25 = 35 and fit, but from index 1 they are 20 + 35 = 55 and do not
        PageRowList list = rowsOfHeights(30, 20, 10, 25).build();

        assertEquals(2, list.getLastStart());
    }

    @Test
    void getLastStart_isZero_whenEveryRowFits() {
        PageRowList list = rowsOfHeights(10, 10, VIEWPORT_HEIGHT - 20).build();

        assertEquals(0, list.getLastStart());
        assertFalse(list.isOverflowing());
    }

    @Test
    void getLastStart_isZero_whenThereAreNoRows() {
        PageRowList list = rowsOfHeights().build();

        assertEquals(0, list.getLastStart());
        assertEquals(0, list.getShownRowCount());
        assertFalse(list.hasPeek());
        assertFalse(list.scrollByRows(1));
    }

    @Test
    void scrollByRows_clampsToTheFirstRow_andReportsNoChange() {
        PageRowList list = rowsOfHeights(30, 20, 10, 25).build();

        assertFalse(list.scrollByRows(-5));
        assertEquals(0, list.getFirstRow());
    }

    @Test
    void scrollByRows_clampsToTheLastStart_andReportsNoChangeAtIt() {
        PageRowList list = rowsOfHeights(30, 20, 10, 25).build();

        assertTrue(list.scrollByRows(100));
        assertEquals(list.getLastStart(), list.getFirstRow());
        assertFalse(list.scrollByRows(1));
    }

    @Test
    void scrollByRows_movesOneRowPerNotch() {
        PageRowList list = rowsOfHeights(10, 10, 10, 10, 10, 10).build();

        assertTrue(list.scrollByRows(1));
        assertEquals(1, list.getFirstRow());
        assertTrue(list.scrollByRows(-1));
        assertEquals(0, list.getFirstRow());
    }

    @Test
    void getShownRowCount_countsOnlyRowsLyingWhollyInsideTheViewport() {
        PageRowList list = rowsOfHeights(15, 15, 15, 15).build();

        assertEquals(2, list.getShownRowCount());
        assertEquals(30, list.getShownRowsHeight());
    }

    @Test
    void build_clampsTheInitialFirstRow_toTheScrollRange() {
        PageRowList tooLate = rowsOfHeights(10, 10, 10, 10, 10, 10).initialFirstRow(99).build();
        PageRowList tooEarly = rowsOfHeights(10, 10, 10, 10, 10, 10).initialFirstRow(-4).build();

        assertEquals(tooLate.getLastStart(), tooLate.getFirstRow());
        assertEquals(0, tooEarly.getFirstRow());
    }

    @Test
    void build_startsAtTheEnd_whenGivenTheLastRowsIndex() {
        int[] heights = {10, 10, 10, 10, 10, 10};

        PageRowList list = rowsOfHeights(heights).initialFirstRow(heights.length - 1).build();

        assertEquals(list.getLastStart(), list.getFirstRow());
    }

    @Test
    void build_rejectsARowTallerThanTheViewport() {
        assertThrows(IllegalArgumentException.class, () -> rowsOfHeights(10, VIEWPORT_HEIGHT + 1).build());
    }

    @Test
    void build_rejectsARowShorterThanOnePixel() {
        assertThrows(IllegalArgumentException.class, () -> rowsOfHeights(10, 0).build());
    }

    @Test
    void keepPlaceFrom_keepsTheRowWhoseKeyWasFirstShown_whenRowsAreAddedAbove() {
        PageRowList previous = rowsWithKeys(List.of("a", "b", "c", "d", "e", "f", "g"), 1);
        PageRowList rebuilt = rowsWithKeys(List.of("new", "a", "b", "c", "d", "e", "f", "g"), 0);

        rebuilt.keepPlaceFrom(previous);

        assertEquals(2, rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_takesTheFirstLaterKeyStillPresent_whenTheFirstShownKeyIsGone() {
        PageRowList previous = rowsWithKeys(List.of("a", "b", "c", "d", "e", "f", "g"), 1);
        PageRowList rebuilt = rowsWithKeys(List.of("a", "d", "c", "e", "f", "g", "h", "i"), 0);

        rebuilt.keepPlaceFrom(previous);

        // Key "b" is gone, so "c" takes the top, though "d" comes first in the rebuilt list
        assertEquals(2, rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_goesToTheLastStart_whenNoLaterKeyIsPresent() {
        PageRowList previous = rowsWithKeys(List.of("a", "b", "c", "d", "e", "f", "g"), 1);
        PageRowList rebuilt = rowsWithKeys(List.of("a", "x", "y", "z", "w", "v", "u"), 0);

        rebuilt.keepPlaceFrom(previous);

        assertEquals(rebuilt.getLastStart(), rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_followsTheEnd_whenThePreviousListWasAtItsLastStart() {
        PageRowList previous = rowsWithKeys(List.of("a", "b", "c", "d", "e", "f", "g"), 99);
        PageRowList rebuilt = rowsWithKeys(List.of("a", "b", "c", "d", "e", "f", "g", "h", "i"), 0);

        rebuilt.keepPlaceFrom(previous);

        assertEquals(rebuilt.getLastStart(), rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_followsTheEnd_whenThePreviousListFitItsViewport() {
        PageRowList previous = rowsWithKeys(List.of("a", "b"), 0);
        PageRowList rebuilt = rowsWithKeys(List.of("a", "b", "c", "d", "e", "f", "g"), 0);

        rebuilt.keepPlaceFrom(previous);

        assertEquals(rebuilt.getLastStart(), rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_clampsAKeptRowPastTheRebuiltLastStart() {
        PageRowList previous = rowsWithKeys(List.of("a", "b", "c", "d", "e", "f", "g"), 2);
        PageRowList rebuilt = rowsWithKeys(List.of("a", "b", "x", "y", "z", "w", "v", "c"), 0);

        rebuilt.keepPlaceFrom(previous);

        assertEquals(rebuilt.getLastStart(), rebuilt.getFirstRow());
    }

    @Test
    void hasPeek_isTrue_whenRowsLieBelowAndMoreThanTheThinSliverRemains() {
        // Shown 10 + 10 + 10 = 30 px of 40, leaving 10 px with a fourth row below
        PageRowList list = rowsOfHeights(10, 10, 10, 20, 10).peeks(true).build();

        assertTrue(list.hasPeek());
        assertEquals(3, list.getPeekRow());
        assertEquals(VIEWPORT_HEIGHT - 30, list.getPeekHeight());
    }

    @Test
    void hasPeek_isTrue_justPastTheThinSliver() {
        int shownHeight = VIEWPORT_HEIGHT - THIN_SLIVER - 1;
        PageRowList list = rowsOfHeights(shownHeight, VIEWPORT_HEIGHT).peeks(true).build();

        assertTrue(list.hasPeek());
    }

    @Test
    void hasPeek_isFalse_atExactlyTheThinSliver() {
        int shownHeight = VIEWPORT_HEIGHT - THIN_SLIVER;
        PageRowList list = rowsOfHeights(shownHeight, VIEWPORT_HEIGHT).peeks(true).build();

        assertFalse(list.hasPeek());
    }

    @Test
    void hasPeek_isFalse_atTheLastStart_whateverSpaceRemains() {
        PageRowList list = rowsOfHeights(10, 10, 10, 20, 10).peeks(true).initialFirstRow(99).build();

        assertEquals(list.getLastStart(), list.getFirstRow());
        assertFalse(list.hasPeek());
    }

    @Test
    void hasPeek_isFalse_whenTheListDoesNotPeek() {
        PageRowList list = rowsOfHeights(10, 10, 10, 20, 10).build();

        assertFalse(list.hasPeek());
    }

    @Test
    void thumbIsAbsent_whenTheRowsFit() {
        PageRowList list = rowsOfHeights(10, 10).build();

        assertEquals(0, list.getThumbHeight());
        assertEquals(0, list.getThumbTop());
    }

    @Test
    void thumbStaysInsideTheViewport_andMeetsItsBottomAtTheLastStart() {
        PageRowList list = rowsOfHeights(10, 10, 10, 10, 10, 10, 10, 10).build();

        for (int row = 0; row <= list.getLastStart(); row++) {
            assertTrue(list.getThumbTop() >= 0);
            assertTrue(list.getThumbTop() + list.getThumbHeight() <= VIEWPORT_HEIGHT);
            list.scrollByRows(1);
        }
        assertEquals(VIEWPORT_HEIGHT, list.getThumbTop() + list.getThumbHeight());
    }

    @Test
    void getThumbHeight_isShorterForMoreContent() {
        PageRowList shorter = rowsOfHeights(10, 10, 10, 10, 10, 10).build();
        PageRowList longer = rowsOfHeights(10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10).build();

        assertTrue(longer.getThumbHeight() < shorter.getThumbHeight());
    }

}
