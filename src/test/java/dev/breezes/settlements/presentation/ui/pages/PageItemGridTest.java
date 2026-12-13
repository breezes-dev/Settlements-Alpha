package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageItemGridTest {

    private static final int DECLARED_ROWS = 3;
    private static final int COLUMNS = PageItemGrid.COLUMNS;
    private static final int PITCH = PageItemGrid.PITCH;
    private static final int CELL_SIZE = PageItemGrid.CELL_SIZE;

    /**
     * The cell count that fills exactly the given number of rows.
     */
    private static int cellsFillingRows(int rows) {
        return rows * COLUMNS;
    }

    private static PageItemGrid gridOfCells(int cellCount) {
        return PageItemGrid.builder()
                .declaredRows(DECLARED_ROWS)
                .cellCount(cellCount)
                .build();
    }

    @Test
    void getHeight_isTheDeclaredRowsHeight_whetherOrNotCellsFillThem() {
        // Arrange
        PageItemGrid empty = gridOfCells(0);
        PageItemGrid partlyFilled = gridOfCells(COLUMNS + 2);
        PageItemGrid overflowing = gridOfCells(cellsFillingRows(DECLARED_ROWS + 2));

        // Act
        int emptyHeight = empty.getHeight();
        int partlyFilledHeight = partlyFilled.getHeight();
        int overflowingHeight = overflowing.getHeight();

        // Assert
        int expected = (DECLARED_ROWS - 1) * PITCH + CELL_SIZE;
        assertEquals(expected, emptyHeight);
        assertEquals(expected, partlyFilledHeight);
        assertEquals(expected, overflowingHeight);
    }

    @Test
    void cellPositions_followTheColumnAndTheRowsFromTheFirstShownRow() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS + 2));
        grid.scrollByRows(1);
        int cellInSecondColumnOfFirstShownRow = COLUMNS + 1;

        // Act
        int left = PageItemGrid.leftOffsetOf(cellInSecondColumnOfFirstShownRow);
        int top = grid.topOffsetOf(cellInSecondColumnOfFirstShownRow);

        // Assert
        assertEquals(PITCH, left);
        assertEquals(0, top);
        assertEquals(PITCH, grid.topOffsetOf(2 * COLUMNS));
    }

    @Test
    void cellIndexAt_findsTheCellUnderThePixel_acrossItsWholePitchWidth() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS));
        int thirdColumn = 2;
        int secondRow = 1;

        // Act
        int atCellsLeftEdge = grid.cellIndexAt(thirdColumn * PITCH, secondRow * PITCH);
        int atCellsRightmostPitchPixel = grid.cellIndexAt(thirdColumn * PITCH + PITCH - 1, secondRow * PITCH);
        int atCellsBottomPixel = grid.cellIndexAt(thirdColumn * PITCH, secondRow * PITCH + CELL_SIZE - 1);

        // Assert
        int expected = secondRow * COLUMNS + thirdColumn;
        assertEquals(expected, atCellsLeftEdge);
        assertEquals(expected, atCellsRightmostPitchPixel);
        assertEquals(expected, atCellsBottomPixel);
    }

    @Test
    void cellIndexAt_isNone_inTheGapBetweenRows() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS));

        // Act
        int firstGapPixel = grid.cellIndexAt(0, CELL_SIZE);
        int lastGapPixel = grid.cellIndexAt(0, PITCH - 1);

        // Assert
        assertEquals(-1, firstGapPixel);
        assertEquals(-1, lastGapPixel);
    }

    @Test
    void cellIndexAt_isNone_outsideTheGridsPitchBounds() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS));

        // Act
        int left = grid.cellIndexAt(-1, 0);
        int right = grid.cellIndexAt(COLUMNS * PITCH, 0);
        int above = grid.cellIndexAt(0, -1);
        int below = grid.cellIndexAt(0, grid.getHeight());

        // Assert
        assertEquals(-1, left);
        assertEquals(-1, right);
        assertEquals(-1, above);
        assertEquals(-1, below);
    }

    @Test
    void cellIndexAt_isNone_whereTheCellDoesNotExist() {
        // Arrange
        int cellsInLastRow = 2;
        PageItemGrid grid = gridOfCells(2 * COLUMNS + cellsInLastRow);

        // Act
        int lastExistingCell = grid.cellIndexAt((cellsInLastRow - 1) * PITCH, 2 * PITCH);
        int firstMissingCell = grid.cellIndexAt(cellsInLastRow * PITCH, 2 * PITCH);

        // Assert
        assertEquals(2 * COLUMNS + cellsInLastRow - 1, lastExistingCell);
        assertEquals(-1, firstMissingCell);
    }

    @Test
    void cellIndexAt_offsetsByTheFirstShownRow_afterScrolling() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS + 4));
        grid.scrollByRows(3);

        // Act
        int topLeftCell = grid.cellIndexAt(0, 0);

        // Assert
        assertEquals(3 * COLUMNS, topLeftCell);
    }

    @Test
    void shownCells_spanTheDeclaredRowsFromTheFirstShownRow_andStopAtTheLastCell() {
        // Arrange
        int cellCount = cellsFillingRows(DECLARED_ROWS + 1) + 3;
        PageItemGrid grid = gridOfCells(cellCount);

        // Act
        int firstBefore = grid.getFirstShownCell();
        int endBefore = grid.getEndShownCell();
        grid.scrollByRows(1);
        int endAfter = grid.getEndShownCell();
        grid.scrollByRows(1);
        int endAtTheLastRow = grid.getEndShownCell();

        // Assert
        assertEquals(0, firstBefore);
        assertEquals(cellsFillingRows(DECLARED_ROWS), endBefore);
        assertEquals(cellsFillingRows(DECLARED_ROWS + 1), endAfter);
        assertEquals(cellCount, endAtTheLastRow);
    }

    @Test
    void scrollByRows_clampsToTheFirstRow_andReportsNoChange() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS + 2));

        // Act
        boolean changed = grid.scrollByRows(-4);

        // Assert
        assertFalse(changed);
        assertEquals(0, grid.getFirstRow());
    }

    @Test
    void scrollByRows_clampsToTheLastStart_andReportsNoChangeAtIt() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS + 2));

        // Act
        boolean changedGoingFar = grid.scrollByRows(100);
        boolean changedAtTheEnd = grid.scrollByRows(1);

        // Assert
        assertTrue(changedGoingFar);
        assertFalse(changedAtTheEnd);
        assertEquals(2, grid.getFirstRow());
        assertEquals(grid.getLastStart(), grid.getFirstRow());
    }

    @Test
    void getLastStart_leavesTheLastRowAtTheBottom_whenTheLastRowIsPartlyFilled() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS) + 1);

        // Act
        int lastStart = grid.getLastStart();

        // Assert
        assertEquals(1, lastStart);
    }

    @Test
    void scrollByRows_changesNothing_whenTheCellsFitTheDeclaredRows() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS));

        // Act
        boolean changed = grid.scrollByRows(1);

        // Assert
        assertFalse(changed);
        assertEquals(0, grid.getLastStart());
        assertFalse(grid.isOverflowing());
    }

    @Test
    void thumb_isPresentOnlyWhileTheCellsOverflow() {
        // Arrange
        PageItemGrid fitting = gridOfCells(cellsFillingRows(DECLARED_ROWS));
        PageItemGrid overflowing = gridOfCells(cellsFillingRows(DECLARED_ROWS) + 1);

        // Act
        int fittingThumbHeight = fitting.getThumbHeight();
        int overflowingThumbHeight = overflowing.getThumbHeight();

        // Assert
        assertEquals(0, fittingThumbHeight);
        assertTrue(overflowingThumbHeight > 0);
        assertTrue(overflowingThumbHeight <= overflowing.getHeight());
    }

    @Test
    void thumb_travelsFromTheTopToTheBottomOfTheGrid_asTheGridScrolls() {
        // Arrange
        PageItemGrid grid = gridOfCells(cellsFillingRows(DECLARED_ROWS + 4));

        // Act
        int topAtStart = grid.getThumbTopOffset();
        grid.scrollByRows(100);
        int bottomAtEnd = grid.getThumbTopOffset() + grid.getThumbHeight();

        // Assert
        assertEquals(0, topAtStart);
        assertEquals(grid.getHeight(), bottomAtEnd);
    }

    @Test
    void keepPlaceFrom_keepsTheSameFirstRow_whenTheNewGridIsAsLong() {
        // Arrange
        PageItemGrid previous = gridOfCells(cellsFillingRows(DECLARED_ROWS + 4));
        previous.scrollByRows(3);
        PageItemGrid rebuilt = gridOfCells(cellsFillingRows(DECLARED_ROWS + 4));

        // Act
        rebuilt.keepPlaceFrom(previous);

        // Assert
        assertEquals(3, rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_keepsTheSameFirstRow_evenWhenThePreviousGridWasAtItsEnd() {
        // Arrange
        PageItemGrid previous = gridOfCells(cellsFillingRows(DECLARED_ROWS + 2));
        previous.scrollByRows(100);
        PageItemGrid rebuilt = gridOfCells(cellsFillingRows(DECLARED_ROWS + 6));

        // Act
        rebuilt.keepPlaceFrom(previous);

        // Assert
        assertEquals(previous.getFirstRow(), rebuilt.getFirstRow());
        assertTrue(rebuilt.getFirstRow() < rebuilt.getLastStart());
    }

    @Test
    void keepPlaceFrom_clampsToTheLastStart_whenTheNewGridIsShorter() {
        // Arrange
        PageItemGrid previous = gridOfCells(cellsFillingRows(DECLARED_ROWS + 6));
        previous.scrollByRows(5);
        PageItemGrid rebuilt = gridOfCells(cellsFillingRows(DECLARED_ROWS + 2));

        // Act
        rebuilt.keepPlaceFrom(previous);

        // Assert
        assertEquals(rebuilt.getLastStart(), rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_goesToTheFirstRow_whenTheNewGridFits() {
        // Arrange
        PageItemGrid previous = gridOfCells(cellsFillingRows(DECLARED_ROWS + 6));
        previous.scrollByRows(5);
        PageItemGrid rebuilt = gridOfCells(cellsFillingRows(DECLARED_ROWS));

        // Act
        rebuilt.keepPlaceFrom(previous);

        // Assert
        assertEquals(0, rebuilt.getFirstRow());
    }

    @Test
    void keepPlaceFrom_staysAtTheFirstRow_whenAnUnscrolledShortGridGrows() {
        // Arrange
        PageItemGrid previous = gridOfCells(COLUMNS);
        PageItemGrid rebuilt = gridOfCells(cellsFillingRows(DECLARED_ROWS + 5));

        // Act
        rebuilt.keepPlaceFrom(previous);

        // Assert
        assertEquals(0, rebuilt.getFirstRow());
    }

    @Test
    void build_rejectsFewerThanOneDeclaredRow() {
        // Arrange
        PageItemGrid.PageItemGridBuilder builder = PageItemGrid.builder().declaredRows(0).cellCount(5);

        // Act
        // Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

}
