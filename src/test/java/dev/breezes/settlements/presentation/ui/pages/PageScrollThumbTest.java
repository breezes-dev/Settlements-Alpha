package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageScrollThumbTest {

    private static final int VIEWPORT_HEIGHT = 90;

    @Test
    void heightOf_isTheViewportsShareOfTheContent() {
        // Half the content is visible, so the thumb spans half the viewport
        assertEquals(VIEWPORT_HEIGHT / 2, PageScrollThumb.heightOf(VIEWPORT_HEIGHT, 2L * VIEWPORT_HEIGHT));
    }

    @Test
    void heightOf_staysATappableSize_forVeryLongContent() {
        int height = PageScrollThumb.heightOf(VIEWPORT_HEIGHT, 1_000_000L * VIEWPORT_HEIGHT);

        assertTrue(height > 1);
        assertEquals(height, PageScrollThumb.heightOf(VIEWPORT_HEIGHT, 2_000_000L * VIEWPORT_HEIGHT));
    }

    @Test
    void heightOf_neverExceedsTheViewport_evenInAShortViewport() {
        assertEquals(3, PageScrollThumb.heightOf(3, 100));
    }

    @Test
    void topOf_runsFromTheViewportTopToItsBottom() {
        int thumbHeight = PageScrollThumb.heightOf(VIEWPORT_HEIGHT, 3L * VIEWPORT_HEIGHT);

        assertEquals(0, PageScrollThumb.topOf(VIEWPORT_HEIGHT, thumbHeight, 0, 5));
        assertEquals(VIEWPORT_HEIGHT, PageScrollThumb.topOf(VIEWPORT_HEIGHT, thumbHeight, 5, 5) + thumbHeight);
    }

}
