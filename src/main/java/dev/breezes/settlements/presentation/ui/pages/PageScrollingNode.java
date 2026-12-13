package dev.breezes.settlements.presentation.ui.pages;

import javax.annotation.Nonnull;

/**
 * A page node the wheel scrolls, which keeps the reader's place across a rebuild from the node it continues.
 */
public interface PageScrollingNode {

    /**
     * Scrolls by the wheel's movement, accumulating fractions between calls. Whole notches are spent even at either end
     * of the range, so none build up against it.
     *
     * @param wheelAmount the wheel's movement in notches, positive toward the start of the content
     * @return whether the place changed
     * @throws IllegalStateException if the node is not laid out
     */
    boolean scrollByWheel(double wheelAmount);

    /**
     * Returns whether the previous node is the same kind of node with an equal scroll identity.
     */
    boolean isContinuationOf(@Nonnull PageScrollingNode previous);

    /**
     * Takes over the reader's place from the node this one continues, clamped to this node's own range.
     *
     * @param previous a laid-out node this one {@link #isContinuationOf continues}
     * @throws IllegalStateException if either node is not laid out
     */
    void keepPlaceFrom(@Nonnull PageScrollingNode previous);

}
