package dev.breezes.settlements.presentation.ui.pages;

import lombok.Getter;
import net.minecraft.client.gui.Font;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A fixed-height scrolling node with a string identity that records which node it kept its place from.
 */
final class TestScrollingNode extends PageNode implements PageScrollingNode {

    private final String identity;

    /**
     * The node this one kept its place from, or null if it kept none.
     */
    @Nullable
    @Getter
    private PageScrollingNode keptPlaceFrom;

    TestScrollingNode(String identity) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        this.identity = identity;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        return 10;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
    }

    @Override
    public boolean scrollByWheel(double wheelAmount) {
        return false;
    }

    @Override
    public boolean isContinuationOf(@Nonnull PageScrollingNode previous) {
        return previous instanceof TestScrollingNode previousNode && previousNode.identity.equals(this.identity);
    }

    @Override
    public void keepPlaceFrom(@Nonnull PageScrollingNode previous) {
        this.keptPlaceFrom = previous;
    }

}
