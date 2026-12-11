package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * A rectangle lying flat on a paper block, parallel to its board, in the block's frame as {@link PaperBlock} measures
 * it, in GUI px. Its top-left corner is the one the open book's reader sees there: nearer the head and, on the right
 * block, nearer the gutter, or on the left block, nearer the fore-edge.
 * <p>
 * It is placed again in place whenever what it rides moves, so a motion moves it without allocating. Until first
 * placed, it is an empty rectangle at the right block's origin.
 */
@Getter
@Setter
@Accessors(chain = true)
final class PaperBlockSurface {

    /**
     * Which block it lies on.
     */
    private PageSide side = PageSide.RIGHT;

    /**
     * Where its edge nearer the gutter lies.
     */
    private float gutterSideX;

    /**
     * Where its edge nearer the head lies.
     */
    private float topY;

    /**
     * Its height above the block's board.
     */
    private float z;

    private int width;
    private int height;

}
