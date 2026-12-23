package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.Font;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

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
     * <p>
     * Allocates nothing in this mod's code, except where a node's own documentation says what it makes.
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
     * Finds the scrolling node that accepts wheel input at the given page pixel, or returns null if none does.
     * This lookup is allocation-free.
     */
    @Nullable
    public PageScrollingNode findScrollingNodeAt(int pageX, int pageY) {
        return null;
    }

    /**
     * Adds this node and then the nodes below it to the list in pre-order: a node comes before its children, which
     * follow in drawing order. A container overrides this to add its children after itself.
     */
    public void collectSubtreeInto(@Nonnull List<PageNode> collected) {
        collected.add(this);
    }

    /**
     * Returns the nodes in this node's subtree that are of the given type, in the order {@link #collectSubtreeInto}
     * walks them.
     */
    public final <T> List<T> collectNodesOfType(@Nonnull Class<T> type) {
        List<PageNode> subtree = new ArrayList<>();
        this.collectSubtreeInto(subtree);
        List<T> matching = new ArrayList<>();
        for (PageNode node : subtree) {
            if (type.isInstance(node)) {
                matching.add(type.cast(node));
            }
        }
        return matching;
    }

    /**
     * Hands each scrolling node in this laid-out tree, in tree order, the reader's place from the first node in the
     * previous tree it continues. Each previous node is used at most once, wherever either node sits in its tree.
     *
     * @param previousTree the laid-out tree whose scrolling nodes supply the places
     * @throws IllegalStateException if a node in a continuing pair is not laid out
     */
    public final void keepScrollPlacesFrom(@Nonnull PageNode previousTree) {
        List<PageScrollingNode> previousNodes = previousTree.collectNodesOfType(PageScrollingNode.class);
        List<PageScrollingNode> rebuiltNodes = this.collectNodesOfType(PageScrollingNode.class);

        boolean[] previousNodeUsed = new boolean[previousNodes.size()];
        for (PageScrollingNode rebuiltNode : rebuiltNodes) {
            for (int previousIndex = 0; previousIndex < previousNodes.size(); previousIndex++) {
                PageScrollingNode previousNode = previousNodes.get(previousIndex);
                if (!previousNodeUsed[previousIndex] && rebuiltNode.isContinuationOf(previousNode)) {
                    previousNodeUsed[previousIndex] = true;
                    rebuiltNode.keepPlaceFrom(previousNode);
                    break;
                }
            }
        }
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
