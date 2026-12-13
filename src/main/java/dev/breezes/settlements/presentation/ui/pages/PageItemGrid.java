package dev.breezes.settlements.presentation.ui.pages;

import lombok.Builder;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

/**
 * The geometry and scroll state of a grid of item cells, filled by rows of {@link #COLUMNS} and showing a fixed number
 * of rows. The first shown row is the scroll, and it moves by whole rows.
 * <p>
 * Positions are offsets from the grid's top-left corner. The cell count is fixed at construction. Queries allocate
 * nothing. Concurrent access requires external synchronization.
 */
public final class PageItemGrid {

    public static final int COLUMNS = 7;

    /**
     * The distance from one cell's left or top edge to the next one's.
     */
    public static final int PITCH = 21;

    /**
     * The width and height of a cell, which is also the height of its hit area.
     */
    public static final int CELL_SIZE = 18;

    private final int declaredRows;
    private final int cellCount;
    private final int totalRows;

    /**
     * The index of the first shown row, from zero to {@link #getLastStart()}.
     */
    @Getter
    private int firstRow;

    /**
     * @param declaredRows the number of rows the grid shows and reserves, at least one
     * @param cellCount    the number of cells the grid holds, at least zero
     * @throws IllegalArgumentException if a count is out of range
     */
    @Builder
    private PageItemGrid(int declaredRows, int cellCount) {
        Validate.isTrue(declaredRows >= 1, "declaredRows must be at least 1, was %d", declaredRows);
        Validate.isTrue(cellCount >= 0, "cellCount must be at least 0, was %d", cellCount);
        this.declaredRows = declaredRows;
        this.cellCount = cellCount;
        this.totalRows = (cellCount + COLUMNS - 1) / COLUMNS;
    }

    /**
     * Returns the left offset of the cell's column.
     */
    public static int leftOffsetOf(int cellIndex) {
        return (cellIndex % COLUMNS) * PITCH;
    }

    /**
     * Returns the grid's height in page pixels, regardless if cells fill its rows.
     */
    public int getHeight() {
        return heightOfRows(this.declaredRows);
    }

    /**
     * Returns the top offset of a shown cell, which is negative for a cell above the first shown row.
     */
    public int topOffsetOf(int cellIndex) {
        return (cellIndex / COLUMNS - this.firstRow) * PITCH;
    }

    /**
     * Returns the index of the first shown cell.
     */
    public int getFirstShownCell() {
        return this.firstRow * COLUMNS;
    }

    /**
     * Returns the index after the last shown cell: at most the declared rows from the first one, and no further than
     * the cells there are.
     */
    public int getEndShownCell() {
        return Math.min(this.cellCount, (this.firstRow + this.declaredRows) * COLUMNS);
    }

    /**
     * Returns whether the cells fill more rows than the grid shows.
     */
    public boolean isOverflowing() {
        return this.totalRows > this.declaredRows;
    }

    /**
     * The end of the scroll range: the first shown row that puts the last row at the bottom, or zero when the cells
     * fit.
     */
    public int getLastStart() {
        return Math.max(0, this.totalRows - this.declaredRows);
    }

    /**
     * Moves the first shown row by whole rows, clamped to the scroll range.
     *
     * @param rowsDown the number of rows to move, positive toward the end
     * @return whether the first row changed
     */
    public boolean scrollByRows(int rowsDown) {
        int before = this.firstRow;
        this.moveTo(Math.clamp((long) this.firstRow + rowsDown, 0, this.getLastStart()));
        return this.firstRow != before;
    }

    /**
     * Takes the reader's place from the previous grid: the same first row, clamped to this grid's own range.
     */
    public void keepPlaceFrom(PageItemGrid previous) {
        this.moveTo(previous.firstRow);
    }

    /**
     * Returns the index of the cell whose hit area holds the offset, or -1 for none. A hit area is a cell's whole pitch
     * wide and its own height tall, so the gaps between rows and the places past the cells there are hold none.
     */
    public int cellIndexAt(int leftOffset, int topOffset) {
        if (leftOffset < 0 || leftOffset >= COLUMNS * PITCH || topOffset < 0 || topOffset >= this.getHeight()
                || topOffset % PITCH >= CELL_SIZE) {
            return -1;
        }
        int cellIndex = (this.firstRow + topOffset / PITCH) * COLUMNS + leftOffset / PITCH;
        if (cellIndex >= this.cellCount) {
            return -1;
        }
        return cellIndex;
    }

    /**
     * Returns the thumb's height in page pixels, or zero when the cells fit.
     */
    public int getThumbHeight() {
        if (!this.isOverflowing()) {
            return 0;
        }
        return PageScrollThumb.heightOf(this.getHeight(), heightOfRows(this.totalRows));
    }

    /**
     * Returns the thumb's top offset from the grid's top in page pixels, or zero when the cells fit.
     */
    public int getThumbTopOffset() {
        if (!this.isOverflowing()) {
            return 0;
        }
        return PageScrollThumb.topOf(this.getHeight(), this.getThumbHeight(), this.firstRow, this.getLastStart());
    }

    private void moveTo(int row) {
        this.firstRow = Math.clamp(row, 0, this.getLastStart());
    }

    private static int heightOfRows(int rows) {
        return (rows - 1) * PITCH + CELL_SIZE;
    }

}
