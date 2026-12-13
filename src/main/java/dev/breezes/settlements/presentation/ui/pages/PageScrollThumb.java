package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The geometry of the scroll thumb at the content column's right edge: where it sits and how tall it is for a scroll
 * position.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageScrollThumb {

    /**
     * The x of the thumb's left edge, inside the content column.
     */
    public static final int LEFT = 155;

    public static final int WIDTH = 2;

    /**
     * The exclusive x that scrolling content stays left of, leaving one pixel of paper before the thumb.
     */
    public static final int CONTENT_RIGHT_LIMIT = LEFT - 1;

    private static final int MINIMUM_HEIGHT = 8;

    /**
     * Returns the thumb's height in page pixels: the viewport's share of the content, at least the minimum and at
     * most the viewport.
     *
     * @param viewportHeight the height of the visible window, in page pixels
     * @param contentHeight  the height of all the content, in page pixels
     */
    public static int heightOf(int viewportHeight, long contentHeight) {
        long proportional = Math.round((double) viewportHeight * viewportHeight / contentHeight);
        return (int) Math.min(viewportHeight, Math.max(MINIMUM_HEIGHT, proportional));
    }

    /**
     * Returns the thumb's top offset from the viewport's top in page pixels. The thumb's bottom meets the viewport's
     * bottom at the last position.
     *
     * @param position     the scroll position, from zero to lastPosition
     * @param lastPosition the final scroll position, at least one
     */
    public static int topOf(int viewportHeight, int thumbHeight, int position, int lastPosition) {
        double scrollFraction = (double) position / lastPosition;
        return (int) Math.round(scrollFraction * (viewportHeight - thumbHeight));
    }

}
