package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.Font;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A drawable part of a page with rectangular bounds in page pixels. A container's bounds enclose its children.
 * <p>
 * Each instance belongs to one position in a page tree because layout stores the position on the node. Lay out the
 * node once before drawing it or querying its content.
 */
@ClientSide
public abstract class PageNode {

    @Getter
    private final int left;

    @Getter
    private final int width;

    /**
     * The page y-coordinate of the top edge. Defaults to zero until layout.
     */
    @Getter
    private int top;

    /**
     * The laid-out height, or zero before layout.
     */
    @Getter
    private int height;

    /**
     * The cached result for the default hit test, or null if unset.
     */
    @Nullable
    @Setter(AccessLevel.PROTECTED)
    private PageHit hit;

    /**
     * Creates a node with a fixed left edge and width.
     */
    protected PageNode(int left, int width) {
        this.left = left;
        this.width = width;
    }

    /**
     * Lays out the node with its top at the given page y-coordinate and updates its height.
     *
     * @param font the font for measuring text
     */
    public final void layOut(@Nonnull Font font, int top) {
        this.top = top;
        this.height = this.layOutContent(font, top);
    }

    /**
     * Lays out the node's content at the given top and prepares it for hit testing.
     *
     * @return the laid-out height in page pixels
     */
    protected abstract int layOutContent(@Nonnull Font font, int top);

    /**
     * Draws the node in its laid-out bounds.
     *
     * @param font the font used to lay out this node
     */
    public abstract void draw(@Nonnull PageCanvas canvas, @Nonnull Font font);

    /**
     * Performs an allocation-free hit test at the given page pixel.
     *
     * @return the hit result, or null if the pixel is outside the node's bounds or has no hit
     */
    @Nullable
    public PageHit hitTestAt(int pageX, int pageY) {
        if (!this.contains(pageX, pageY)) {
            return null;
        }
        return this.hit;
    }

    /**
     * Finds the text block that accepts wheel input at the given page pixel, or returns null if none does.
     * This lookup is allocation-free.
     */
    @Nullable
    public PageTextBlockNode findScrollingBlockAt(int pageX, int pageY) {
        return null;
    }

    /**
     * Restores row offsets in this laid-out node from corresponding text blocks with equal paragraph lists, clamping
     * each offset to the receiving block's scroll range. Blocks correspond when their paths have the same child
     * indexes and pass through containers of the same types and child counts.
     *
     * @param previous the laid-out node supplying the prior offsets
     * @throws IllegalStateException if either block in a corresponding pair has not been laid out
     */
    public void keepScrollFrom(@Nonnull PageNode previous) {
    }

    /**
     * Tests whether the node's bounds contain the given page pixel. The left and top edges are inclusive.
     * The right and bottom edges are exclusive.
     */
    protected final boolean contains(int pageX, int pageY) {
        return pageX >= this.left && pageX < this.left + this.width
                && pageY >= this.top && pageY < this.top + this.height;
    }

}
