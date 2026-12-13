package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A column-wide list of keyed rows that scrolls by whole rows in a fixed-height viewport, with an inset scroll thumb
 * while the rows overflow. The rows are its children, laid out top to bottom with no gap.
 * <p>
 * Only rows lying wholly inside the viewport are drawn and answer hits, plus an optional cut-off peek of the next row
 * that does neither. The node's bounds are the viewport, thumb included.
 */
@ClientSide
public final class PageRowListNode extends PageNode implements PageScrollingNode {

    /**
     * Marks a list whose viewport has a fixed height rather than a bottom edge.
     */
    private static final int NO_VIEWPORT_BOTTOM = -1;

    /**
     * The page y-coordinate of the viewport's exclusive bottom edge, or NO_VIEWPORT_BOTTOM when the viewport has a
     * fixed height.
     */
    private final int viewportBottom;

    /**
     * The viewport's height: fixed when the list was built with one, otherwise the span from the laid-out top to the
     * bottom edge.
     */
    private int viewportHeight;

    private final Object scrollIdentity;
    private final int initialFirstRow;
    private final boolean peeks;
    private final List<Object> keys;
    private final PageNode[] rows;
    private final PageWheelAccumulator wheelAccumulator = new PageWheelAccumulator();

    /**
     * The scroll state, or null before layout.
     */
    @Nullable
    private PageRowList rowList;

    /**
     * The font the rows were laid out with, or null before layout. A scroll lays the rows out again with it.
     */
    @Nullable
    private Font font;

    private PageRowListNode(int viewportHeight,
                            int viewportBottom,
                            @Nonnull Object scrollIdentity,
                            int initialFirstRow,
                            boolean peeks,
                            @Nonnull List<Object> keys,
                            @Nonnull PageNode[] rows) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        this.viewportHeight = viewportHeight;
        this.viewportBottom = viewportBottom;
        this.scrollIdentity = scrollIdentity;
        this.initialFirstRow = initialFirstRow;
        this.peeks = peeks;
        this.keys = keys;
        this.rows = rows;
    }

    /**
     * Starts a builder for a list with the given viewport height and scroll identity.
     *
     * @param viewportHeight the viewport's height in page pixels, at least one
     * @param scrollIdentity a value-equal object: a rebuilt list with an equal one keeps the reader's place
     */
    public static Builder inViewport(int viewportHeight, @Nonnull Object scrollIdentity) {
        Validate.isTrue(viewportHeight >= 1, "viewportHeight must be at least 1, was %d", viewportHeight);
        return new Builder(viewportHeight, NO_VIEWPORT_BOTTOM, scrollIdentity);
    }

    /**
     * Starts a builder for a list whose viewport reaches from wherever the list is laid out down to a page
     * y-coordinate, for a list that takes the room the content above it leaves.
     *
     * @param viewportBottom the page y-coordinate of the viewport's exclusive bottom edge
     * @param scrollIdentity a value-equal object: a rebuilt list with an equal one keeps the reader's place
     */
    public static Builder inViewportDownTo(int viewportBottom, @Nonnull Object scrollIdentity) {
        Validate.isTrue(viewportBottom >= 1, "viewportBottom must be at least 1, was %d", viewportBottom);
        return new Builder(0, viewportBottom, scrollIdentity);
    }

    /**
     * @throws IllegalArgumentException if a row is shorter than one pixel or taller than the viewport
     * @throws IllegalStateException    if a row's height depends on where it is laid out, or the top is not above
     *                                  the bottom edge of a list built to reach one
     */
    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.font = font;
        if (this.viewportBottom != NO_VIEWPORT_BOTTOM) {
            Validate.validState(top < this.viewportBottom, "The list top %d is not above its bottom edge %d", top,
                    this.viewportBottom);
            this.viewportHeight = this.viewportBottom - top;
        }
        int[] rowHeights = new int[this.rows.length];
        int rowTop = top;
        for (int row = 0; row < this.rows.length; row++) {
            this.rows[row].layOut(font, rowTop);
            rowHeights[row] = this.rows[row].getHeight();
            rowTop += rowHeights[row];
        }
        this.rowList = PageRowList.builder()
                .viewportHeight(this.viewportHeight)
                .peeks(this.peeks)
                .keys(this.keys)
                .rowHeights(rowHeights)
                .initialFirstRow(this.initialFirstRow)
                .build();
        this.layOutShownRows();
        return this.viewportHeight;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        PageRowList laidOut = this.requireLaidOut();
        int firstRow = laidOut.getFirstRow();
        for (int row = firstRow; row < firstRow + laidOut.getShownRowCount(); row++) {
            this.rows[row].draw(canvas, font);
        }
        if (laidOut.hasPeek()) {
            int peekTop = this.getTop() + laidOut.getShownRowsHeight();
            canvas.enableScissor(this.getLeft(), peekTop, PageScrollThumb.CONTENT_RIGHT_LIMIT,
                    this.getTop() + this.viewportHeight);
            this.rows[laidOut.getPeekRow()].draw(canvas, font);
            canvas.disableScissor();
        }
        if (laidOut.isOverflowing()) {
            int thumbTop = this.getTop() + laidOut.getThumbTop();
            canvas.fill(PageScrollThumb.LEFT, thumbTop, PageScrollThumb.LEFT + PageScrollThumb.WIDTH,
                    thumbTop + laidOut.getThumbHeight(), PageInks.FAINT);
        }
    }

    /**
     * Returns the hit of the shown row at the pixel. The list itself, its peek, and the space beneath the shown rows
     * have none.
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (this.rowList == null || !this.contains(pageX, pageY)) {
            return null;
        }
        int firstRow = this.rowList.getFirstRow();
        int endRow = firstRow + this.rowList.getShownRowCount();
        for (int row = firstRow; row < endRow; row++) {
            PageHit hit = this.rows[row].hitTestAt(pageX, pageY);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    /**
     * Returns this list for pixels in its viewport while the rows overflow, including at either end of the scroll
     * range.
     */
    @Nullable
    @Override
    public PageScrollingNode findScrollingNodeAt(int pageX, int pageY) {
        if (this.rowList == null || !this.rowList.isOverflowing() || !this.contains(pageX, pageY)) {
            return null;
        }
        return this;
    }

    @Override
    public void collectSubtreeInto(@Nonnull List<PageNode> collected) {
        super.collectSubtreeInto(collected);
        for (PageNode row : this.rows) {
            row.collectSubtreeInto(collected);
        }
    }

    /**
     * Moves the first shown row by one row per accumulated whole wheel notch, clamped to the scroll range.
     */
    @Override
    public boolean scrollByWheel(double wheelAmount) {
        PageRowList laidOut = this.requireLaidOut();
        int wholeNotches = this.wheelAccumulator.wholeNotchesAfterAdding(wheelAmount);
        if (wholeNotches == 0 || !laidOut.scrollByRows(-wholeNotches)) {
            return false;
        }
        this.layOutShownRows();
        return true;
    }

    /**
     * A row list continues a row list with an equal scroll identity.
     */
    @Override
    public boolean isContinuationOf(@Nonnull PageScrollingNode previous) {
        return previous instanceof PageRowListNode previousList
                && previousList.scrollIdentity.equals(this.scrollIdentity);
    }

    @Override
    public void keepPlaceFrom(@Nonnull PageScrollingNode previous) {
        PageRowList laidOut = this.requireLaidOut();
        laidOut.keepPlaceFrom(((PageRowListNode) previous).requireLaidOut());
        this.layOutShownRows();
    }

    /**
     * Lays the shown rows and the peek row out at their page tops, so bounds follow the scroll.
     */
    private void layOutShownRows() {
        PageRowList laidOut = this.requireLaidOut();
        int rowTop = this.getTop();
        int firstRow = laidOut.getFirstRow();
        int endRow = firstRow + laidOut.getShownRowCount();
        for (int row = firstRow; row < endRow; row++) {
            this.layOutRowAt(row, rowTop);
            rowTop += laidOut.getRowHeight(row);
        }
        if (laidOut.hasPeek()) {
            this.layOutRowAt(laidOut.getPeekRow(), rowTop);
        }
    }

    private void layOutRowAt(int row, int rowTop) {
        PageRowList laidOut = this.requireLaidOut();
        PageNode rowNode = this.rows[row];
        rowNode.layOut(this.font, rowTop);
        Validate.validState(rowNode.getHeight() == laidOut.getRowHeight(row),
                "Row %d changed height from %d to %d when laid out at y %d", row, laidOut.getRowHeight(row),
                rowNode.getHeight(), rowTop);
    }

    private PageRowList requireLaidOut() {
        // A direct check avoids allocating an empty varargs array when the node is already laid out
        if (this.rowList == null) {
            throw new IllegalStateException("The row list node is not laid out");
        }
        return this.rowList;
    }

    /**
     * Gathers a list's rows in display order.
     */
    public static final class Builder {

        private final int viewportHeight;
        private final int viewportBottom;
        private final Object scrollIdentity;
        private final List<Object> keys = new ArrayList<>();
        private final List<PageNode> rows = new ArrayList<>();
        private final Set<Object> keysSeen = new HashSet<>();
        private int initialFirstRow;
        private boolean peeks;

        private Builder(int viewportHeight, int viewportBottom, Object scrollIdentity) {
            Validate.notNull(scrollIdentity, "A row list's scroll identity must not be null");
            this.viewportHeight = viewportHeight;
            this.viewportBottom = viewportBottom;
            this.scrollIdentity = scrollIdentity;
        }

        /**
         * Sets the first row shown when nothing continues this list, clamped to the scroll range. Give the last row's
         * index to start at the end. The default is the first row.
         */
        public Builder startingAtRow(int firstRow) {
            this.initialFirstRow = firstRow;
            return this;
        }

        /**
         * Shows the next row cut off beneath the shown rows when room remains for it.
         */
        public Builder peeking() {
            this.peeks = true;
            return this;
        }

        /**
         * Adds the next row.
         *
         * @param key a value-equal object that stays the same for the same row across rebuilds, unique in the list
         * @throws IllegalArgumentException if the key repeats, the row reaches past the thumb's clearance, or the row
         *                                  contains a scrolling node
         */
        public Builder row(@Nonnull Object key, @Nonnull PageNode row) {
            Validate.notNull(key, "A row's key must not be null");
            Validate.notNull(row, "A row must not be null");
            Validate.isTrue(this.keysSeen.add(key), "Row key %s is used twice", key);
            Validate.isTrue(row.getLeft() + row.getWidth() <= PageScrollThumb.CONTENT_RIGHT_LIMIT,
                    "Row %s reaches x %d, past the limit of %d", key, row.getLeft() + row.getWidth(),
                    PageScrollThumb.CONTENT_RIGHT_LIMIT);
            Validate.isTrue(row.collectNodesOfType(PageScrollingNode.class).isEmpty(),
                    "Row %s contains a scrolling node", key);
            this.keys.add(key);
            this.rows.add(row);
            return this;
        }

        public PageRowListNode build() {
            return new PageRowListNode(this.viewportHeight, this.viewportBottom, this.scrollIdentity,
                    this.initialFirstRow, this.peeks, List.copyOf(this.keys), this.rows.toArray(new PageNode[0]));
        }

    }

}
