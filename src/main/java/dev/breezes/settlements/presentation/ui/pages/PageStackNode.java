package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.Font;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A vertical stack of page nodes.
 * <p>
 * Each child after the first starts at the preceding child's bottom plus its configured gap.
 * The stack spans from the leftmost child edge to the rightmost and extends to the last child's bottom.
 */
@ClientSide
public final class PageStackNode extends PageNode {

    private final PageNode[] children;

    /**
     * The gaps above children in page pixels, indexed in child order.
     */
    private final int[] gapsAbove;

    private PageStackNode(@Nonnull PageNode[] children, @Nonnull int[] gapsAbove, int left, int width) {
        super(left, width);
        this.children = children;
        this.gapsAbove = gapsAbove;
    }

    /**
     * Starts a builder with the first child at the top of the stack.
     */
    public static Builder startingWith(@Nonnull PageNode firstChild) {
        return new Builder(firstChild);
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        int childTop = top;
        for (int childIndex = 0; childIndex < this.children.length; childIndex++) {
            childTop += this.gapsAbove[childIndex];
            PageNode child = this.children[childIndex];
            child.layOut(font, childTop);
            childTop += child.getHeight();
        }
        return childTop - top;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        for (PageNode child : this.children) {
            child.draw(canvas, font);
        }
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (!this.contains(pageX, pageY)) {
            return null;
        }
        for (int childIndex = 0; childIndex < this.children.length; childIndex++) {
            PageHit hit = this.children[childIndex].hitTestAt(pageX, pageY);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    @Nullable
    @Override
    public PageTextBlockNode findScrollingBlockAt(int pageX, int pageY) {
        if (!this.contains(pageX, pageY)) {
            return null;
        }
        for (int childIndex = 0; childIndex < this.children.length; childIndex++) {
            PageTextBlockNode block = this.children[childIndex].findScrollingBlockAt(pageX, pageY);
            if (block != null) {
                return block;
            }
        }
        return null;
    }

    @Override
    public void keepScrollFrom(@Nonnull PageNode previous) {
        if (!(previous instanceof PageStackNode previousStack)
                || previousStack.children.length != this.children.length) {
            return;
        }
        for (int childIndex = 0; childIndex < this.children.length; childIndex++) {
            this.children[childIndex].keepScrollFrom(previousStack.children[childIndex]);
        }
    }

    /**
     * Builds a stack in the order children are added.
     */
    public static final class Builder {

        private final List<PageNode> children = new ArrayList<>();
        private final IntArrayList gapsAbove = new IntArrayList();

        private Builder(@Nonnull PageNode firstChild) {
            this.thenAfterGap(0, firstChild);
        }

        /**
         * Adds the next child below the preceding child.
         *
         * @param gapAbove the vertical gap in page pixels, at least zero
         */
        public Builder thenAfterGap(int gapAbove, @Nonnull PageNode child) {
            Validate.isTrue(gapAbove >= 0, "gapAbove must be at least 0, was %d", gapAbove);
            Validate.notNull(child, "A stack's child must not be null");
            this.children.add(child);
            this.gapsAbove.add(gapAbove);
            return this;
        }

        public PageStackNode build() {
            int left = Integer.MAX_VALUE;
            int right = Integer.MIN_VALUE;
            for (PageNode child : this.children) {
                left = Math.min(left, child.getLeft());
                right = Math.max(right, child.getLeft() + child.getWidth());
            }
            return new PageStackNode(this.children.toArray(new PageNode[0]), this.gapsAbove.toIntArray(), left,
                    right - left);
        }

    }

}
