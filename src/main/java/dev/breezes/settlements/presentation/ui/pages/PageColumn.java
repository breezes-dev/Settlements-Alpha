package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The content column every page's printing lies in, in page px on the fixed page grid.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageColumn {

    /**
     * The x of the column's left edge.
     */
    public static final int LEFT = 5;

    public static final int WIDTH = 152;

    /**
     * The y of the column's top edge.
     */
    public static final int TOP = 5;

    /**
     * The y just below the column's bottom row.
     */
    public static final int BOTTOM = 195;

    /**
     * The exclusive bottom y-coordinate of the content column on a page with an arrow. This boundary keeps content
     * and decorations out of the turn row.
     */
    public static final int BOTTOM_ABOVE_TURN_ROW = 180;

    /**
     * The exclusive right edge of row content, which leaves room for the row list's scrollbar thumb and its margin.
     */
    public static final int ROW_CONTENT_RIGHT = 153;

    /**
     * The x body text starts at, one pixel inside the column.
     */
    public static final int TEXT_LEFT = LEFT + 1;

    /**
     * How wide body text may run from TEXT_LEFT, to the column's right edge, counted as Font.width counts it.
     */
    public static final int TEXT_WIDTH = LEFT + WIDTH - TEXT_LEFT;

}
