package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * A column-wide grid of item cells that scrolls by whole rows in a fixed number of declared rows, with an inset scroll
 * thumb while the cells overflow. It keeps its declared height whether its rows are full, partly filled, or empty.
 * <p>
 * Only the cells in the shown rows are drawn and answer hits. A grid with no cells draws its empty line, when it has
 * one, and nothing otherwise. The node's bounds are the column's full width, thumb included.
 */
@ClientSide
public final class PageItemGridNode extends PageNode implements PageScrollingNode, PageCyclingNode {

    /**
     * How much of a ghosted cell's item shows, from 0 (none) to 1 (as a lit cell).
     */
    private static final float GHOST_OPACITY = 0.45F;

    private final int declaredRows;
    private final Object scrollIdentity;
    private final PageItemCell[] cells;

    /**
     * The line shown in place of cells when there are none, or null for a grid that shows nothing then.
     */
    @Nullable
    private final PageTextLineNode emptyLine;

    private final PageWheelAccumulator wheelAccumulator = new PageWheelAccumulator();

    /**
     * Each cell's printed count as laid out, parallel to the cells, with null for a cell that prints none. Empty
     * before layout.
     */
    private PageItemCell.LaidOutCount[] laidOutCounts = new PageItemCell.LaidOutCount[0];

    /**
     * The cycle step the next draw shows and the hit test answers for, 0 until set.
     */
    private long cycleStep;

    /**
     * The scroll state, or null before layout.
     */
    @Nullable
    private PageItemGrid grid;

    /**
     * @param declaredRows   the number of rows the grid shows and reserves, at least one
     * @param scrollIdentity a value-equal object: a rebuilt grid with an equal one keeps the reader's place
     * @param cells          the cells in reading order, row by row
     * @param emptyText      the secondary line to show in place of the cells when there are none, or null to show
     *                       nothing
     * @throws IllegalArgumentException if the declared rows are fewer than one
     */
    @Builder
    private PageItemGridNode(int declaredRows,
                             @Nonnull Object scrollIdentity,
                             @Nonnull List<PageItemCell> cells,
                             @Nullable Component emptyText) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        Validate.isTrue(declaredRows >= 1, "declaredRows must be at least 1, was %d", declaredRows);
        Validate.notNull(scrollIdentity, "An item grid's scroll identity must not be null");
        Validate.notNull(cells, "An item grid needs its cells");
        this.declaredRows = declaredRows;
        this.scrollIdentity = scrollIdentity;
        this.cells = cells.toArray(new PageItemCell[0]);
        PageTextLineNode emptyLineNode = null;
        if (emptyText != null) {
            emptyLineNode = PageTextLineNode.builder()
                    .text(emptyText)
                    .ink(PageInks.SECONDARY)
                    .left(PageColumn.TEXT_LEFT)
                    .roomWidth(PageColumn.ROW_CONTENT_RIGHT - PageColumn.TEXT_LEFT)
                    .build();
        }
        this.emptyLine = emptyLineNode;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.grid = PageItemGrid.builder()
                .declaredRows(this.declaredRows)
                .cellCount(this.cells.length)
                .build();
        this.laidOutCounts = new PageItemCell.LaidOutCount[this.cells.length];
        for (int cellIndex = 0; cellIndex < this.cells.length; cellIndex++) {
            this.laidOutCounts[cellIndex] = this.cells[cellIndex].layOutCount(font);
        }
        if (this.emptyLine != null) {
            this.emptyLine.layOut(font, top + 5);
        }
        return this.grid.getHeight();
    }

    /**
     * Draws the shown cells and the thumb. The ghosted cells come first, because one fade over the whole grid ghosts
     * them together and would fade a lit cell drawn before it.
     */
    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        PageItemGrid laidOut = this.requireLaidOut();
        if (this.cells.length == 0) {
            if (this.emptyLine != null) {
                this.emptyLine.draw(canvas, font);
            }
            return;
        }

        int firstCell = laidOut.getFirstShownCell();
        int endCell = laidOut.getEndShownCell();
        boolean anyGhosted = false;
        for (int cellIndex = firstCell; cellIndex < endCell; cellIndex++) {
            PageItemCell cell = this.cells[cellIndex];
            if (cell.ghosted()) {
                cell.drawItemAndMark(canvas, font, this.getLeft() + PageItemGrid.leftOffsetOf(cellIndex),
                        this.getTop() + laidOut.topOffsetOf(cellIndex), this.cycleStep);
                anyGhosted = true;
            }
        }
        if (anyGhosted) {
            // The fade reaches 1 px above and left of the grid, so a ghosted mark's halo fades with the mark; that band
            // is bare paper, which the fade leaves unchanged
            canvas.fadeTowardGround(this.getLeft() - 1, this.getTop() - 1,
                    this.getLeft() + PageItemGrid.COLUMNS * PageItemGrid.PITCH, this.getTop() + this.getHeight(),
                    1.0F - GHOST_OPACITY);
        }
        for (int cellIndex = firstCell; cellIndex < endCell; cellIndex++) {
            PageItemCell cell = this.cells[cellIndex];
            if (!cell.ghosted()) {
                int cellLeft = this.getLeft() + PageItemGrid.leftOffsetOf(cellIndex);
                int cellTop = this.getTop() + laidOut.topOffsetOf(cellIndex);
                cell.drawItemAndMark(canvas, font, cellLeft, cellTop, this.cycleStep);
                PageItemCell.LaidOutCount laidOutCount = this.laidOutCounts[cellIndex];
                if (laidOutCount != null) {
                    cell.drawCount(canvas, font, laidOutCount, cellLeft, cellTop);
                }
            }
        }
        if (laidOut.isOverflowing()) {
            int thumbTop = this.getTop() + laidOut.getThumbTopOffset();
            canvas.fill(PageScrollThumb.LEFT, thumbTop, PageScrollThumb.LEFT + PageScrollThumb.WIDTH,
                    thumbTop + laidOut.getThumbHeight(), PageInks.FAINT);
        }
    }

    /**
     * Returns the hit of the shown cell whose hit area holds the pixel, as that cell answers for the item it shows at
     * the cycle step last set, or the empty line's hit when there are no cells. The gaps between rows and the places
     * past the last cell have none.
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (this.grid == null || !this.contains(pageX, pageY)) {
            return null;
        }
        if (this.cells.length == 0) {
            if (this.emptyLine == null) {
                return null;
            }
            return this.emptyLine.hitTestAt(pageX, pageY);
        }
        int cellIndex = this.grid.cellIndexAt(pageX - this.getLeft(), pageY - this.getTop());
        if (cellIndex < 0) {
            return null;
        }
        return this.cells[cellIndex].hitAt(this.cycleStep);
    }

    /**
     * Returns this grid for pixels in its bounds while the cells overflow, including at either end of the scroll
     * range.
     */
    @Nullable
    @Override
    public PageScrollingNode findScrollingNodeAt(int pageX, int pageY) {
        if (this.grid == null || !this.grid.isOverflowing() || !this.contains(pageX, pageY)) {
            return null;
        }
        return this;
    }

    /**
     * Returns whether a cell in the shown rows has more than one item. A cycling cell scrolled out of view does not
     * count.
     */
    @Override
    public boolean showsCyclingContent() {
        if (this.grid == null) {
            return false;
        }
        int endCell = this.grid.getEndShownCell();
        for (int cellIndex = this.grid.getFirstShownCell(); cellIndex < endCell; cellIndex++) {
            if (this.cells[cellIndex].cycles()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void showCycleStep(long cycleStep) {
        this.cycleStep = cycleStep;
    }

    /**
     * Moves the first shown row by one row per accumulated whole wheel notch, clamped to the scroll range.
     */
    @Override
    public boolean scrollByWheel(double wheelAmount) {
        PageItemGrid laidOut = this.requireLaidOut();
        int wholeNotches = this.wheelAccumulator.wholeNotchesAfterAdding(wheelAmount);
        return wholeNotches != 0 && laidOut.scrollByRows(-wholeNotches);
    }

    /**
     * An item grid continues an item grid with an equal scroll identity.
     */
    @Override
    public boolean isContinuationOf(@Nonnull PageScrollingNode previous) {
        return previous instanceof PageItemGridNode previousGrid
                && previousGrid.scrollIdentity.equals(this.scrollIdentity);
    }

    /**
     * Takes the previous grid's first shown row, clamped to this grid's own range.
     */
    @Override
    public void keepPlaceFrom(@Nonnull PageScrollingNode previous) {
        this.requireLaidOut().keepPlaceFrom(((PageItemGridNode) previous).requireLaidOut());
    }

    private PageItemGrid requireLaidOut() {
        // A direct check avoids allocating an empty varargs array when the node is already laid out
        if (this.grid == null) {
            throw new IllegalStateException("The item grid node is not laid out");
        }
        return this.grid;
    }

}
