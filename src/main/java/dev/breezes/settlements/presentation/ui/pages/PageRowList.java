package dev.breezes.settlements.presentation.ui.pages;

import lombok.Builder;
import lombok.Getter;
import org.apache.commons.lang3.Validate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The scroll state of a list of keyed rows of varying height in a fixed viewport. The first shown row is the scroll,
 * and it moves by whole rows.
 * <p>
 * Row heights and keys are fixed at construction. Queries allocate nothing. Concurrent access requires external
 * synchronization.
 */
public final class PageRowList {

    private final int viewportHeight;
    private final boolean peeks;
    private final List<Object> keys;
    private final int[] rowHeights;
    private final long contentHeight;

    /**
     * The smallest first row from which every remaining row fits in the viewport, or zero when there are no rows.
     */
    @Getter
    private final int lastStart;

    /**
     * The index of the first shown row, from zero to {@link #getLastStart()}.
     */
    @Getter
    private int firstRow;

    /**
     * The number of rows lying wholly inside the viewport from the first row.
     */
    @Getter
    private int shownRowCount;

    /**
     * The total height of the shown rows in page pixels.
     */
    @Getter
    private int shownRowsHeight;

    /**
     * @param viewportHeight  the viewport's height in page pixels, at least one
     * @param peeks           whether the next row shows cut off beneath the shown rows
     * @param keys            each row's key in row order, unique within the list
     * @param rowHeights      each row's height in page pixels, from one to the viewport's height
     * @param initialFirstRow the first row to show, clamped to the scroll range
     * @throws IllegalArgumentException if the counts differ, or a height or the viewport is out of range
     */
    @Builder
    private PageRowList(int viewportHeight,
                        boolean peeks,
                        List<?> keys,
                        int[] rowHeights,
                        int initialFirstRow) {
        Validate.isTrue(viewportHeight >= 1, "viewportHeight must be at least 1, was %d", viewportHeight);
        Validate.isTrue(keys.size() == rowHeights.length,
                "There must be one height per key, got %d heights for %d keys", rowHeights.length, keys.size());
        long total = 0;
        for (int rowIndex = 0; rowIndex < rowHeights.length; rowIndex++) {
            Validate.isTrue(rowHeights[rowIndex] >= 1 && rowHeights[rowIndex] <= viewportHeight,
                    "Row %d must be 1 to %d px tall, was %d", rowIndex, viewportHeight, rowHeights[rowIndex]);
            total += rowHeights[rowIndex];
        }
        this.viewportHeight = viewportHeight;
        this.peeks = peeks;
        this.keys = List.copyOf(keys);
        this.rowHeights = rowHeights.clone();
        this.contentHeight = total;

        int start = rowHeights.length;
        int heightFromStart = 0;
        while (start > 0 && heightFromStart + rowHeights[start - 1] <= viewportHeight) {
            start--;
            heightFromStart += rowHeights[start];
        }
        this.lastStart = start;
        this.moveTo(initialFirstRow);
    }

    public int getRowCount() {
        return this.rowHeights.length;
    }

    public int getRowHeight(int row) {
        return this.rowHeights[row];
    }

    /**
     * Returns whether the rows are taller together than the viewport.
     */
    public boolean isOverflowing() {
        return this.contentHeight > this.viewportHeight;
    }

    /**
     * Returns whether a cut-off row shows beneath the shown rows: the list peeks, rows lie below the shown ones, and
     * more than 3 px of the viewport remain.
     */
    public boolean hasPeek() {
        return this.peeks
                && this.firstRow + this.shownRowCount < this.rowHeights.length
                && this.getPeekHeight() > 3;
    }

    /**
     * Returns the index of the row after the shown rows, which is the peek row when {@link #hasPeek()}.
     */
    public int getPeekRow() {
        return this.firstRow + this.shownRowCount;
    }

    /**
     * Returns the viewport height left beneath the shown rows, in page pixels. The peek is clipped to it.
     */
    public int getPeekHeight() {
        return this.viewportHeight - this.shownRowsHeight;
    }

    /**
     * Moves the first shown row by whole rows, clamped to the scroll range.
     *
     * @param rowsDown the number of rows to move, positive toward the end
     * @return whether the first row changed
     */
    public boolean scrollByRows(int rowsDown) {
        int before = this.firstRow;
        this.moveTo((int) Math.clamp((long) this.firstRow + rowsDown, 0, this.lastStart));
        return this.firstRow != before;
    }

    /**
     * Takes the reader's place from the previous list. A previous list at its last start, which includes one that
     * fits its viewport, puts this one at its own last start. Otherwise the row whose key was first shown in the
     * previous list takes the top. If that key is gone, the first key after it in the previous list that is still here
     * does, and if none is, this list goes to its last start.
     */
    public void keepPlaceFrom(PageRowList previous) {
        if (previous.firstRow >= previous.lastStart) {
            this.moveTo(this.lastStart);
            return;
        }
        Map<Object, Integer> rowOfKey = new HashMap<>();
        for (int row = 0; row < this.keys.size(); row++) {
            rowOfKey.put(this.keys.get(row), row);
        }
        for (int previousRow = previous.firstRow; previousRow < previous.keys.size(); previousRow++) {
            Integer row = rowOfKey.get(previous.keys.get(previousRow));
            if (row != null) {
                this.moveTo(row);
                return;
            }
        }
        this.moveTo(this.lastStart);
    }

    /**
     * Returns the thumb's height in page pixels, or zero when the rows fit the viewport.
     */
    public int getThumbHeight() {
        if (!this.isOverflowing()) {
            return 0;
        }
        return PageScrollThumb.heightOf(this.viewportHeight, this.contentHeight);
    }

    /**
     * Returns the thumb's top offset from the viewport's top in page pixels, or zero when the rows fit the viewport.
     */
    public int getThumbTop() {
        if (!this.isOverflowing()) {
            return 0;
        }
        return PageScrollThumb.topOf(this.viewportHeight, this.getThumbHeight(), this.firstRow, this.lastStart);
    }

    private void moveTo(int row) {
        this.firstRow = Math.clamp(row, 0, this.lastStart);
        int count = 0;
        int height = 0;
        while (this.firstRow + count < this.rowHeights.length
                && height + this.rowHeights[this.firstRow + count] <= this.viewportHeight) {
            height += this.rowHeights[this.firstRow + count];
            count++;
        }
        this.shownRowCount = count;
        this.shownRowsHeight = height;
    }

}
