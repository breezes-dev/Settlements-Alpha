package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageIconStripLayoutTest {

    /**
     * A label width far narrower than the row, leaving room for several icons.
     */
    private static final int SHORT_LABEL_WIDTH = 40;

    /**
     * The label width that places the third icon's right edge at the content limit, so one more pixel excludes it.
     */
    private static final int LABEL_WIDTH_ENDING_THIRD_ICON_AT_EDGE = labelWidthEndingIconAtEdge(2);

    /**
     * Icons shift one pixel for each pixel of label width, so the width is measured from a strip with no label.
     */
    private static int labelWidthEndingIconAtEdge(int icon) {
        int iconRightWithNoLabel = PageIconStripLayout.of(0, icon + 1).iconLeft(icon) + PageItemIconNode.SIZE;
        return PageColumn.ROW_CONTENT_RIGHT - iconRightWithNoLabel;
    }

    @Test
    void of_startsTheFirstIconPastTheLabel() {
        PageIconStripLayout layout = PageIconStripLayout.of(SHORT_LABEL_WIDTH, 2);

        assertTrue(layout.firstIconLeft() > PageIconStripLayout.LABEL_LEFT + SHORT_LABEL_WIDTH);
    }

    @Test
    void iconLeft_spacesIconsEvenly_withoutOverlap() {
        PageIconStripLayout layout = PageIconStripLayout.of(SHORT_LABEL_WIDTH, 3);

        int firstStep = layout.iconLeft(1) - layout.iconLeft(0);
        assertEquals(firstStep, layout.iconLeft(2) - layout.iconLeft(1));
        assertTrue(firstStep >= PageItemIconNode.SIZE);
    }

    @Test
    void of_showsEveryEntry_whenTheyAllFit() {
        assertEquals(3, PageIconStripLayout.of(SHORT_LABEL_WIDTH, 3).shownIconCount());
    }

    @Test
    void of_keepsAnIconWhoseRightEdgeIsExactlyAtTheContentEdge_andLeavesOutTheNext() {
        PageIconStripLayout layout = PageIconStripLayout.of(LABEL_WIDTH_ENDING_THIRD_ICON_AT_EDGE, 6);

        assertEquals(3, layout.shownIconCount());
        assertEquals(PageColumn.ROW_CONTENT_RIGHT, layout.iconLeft(2) + PageItemIconNode.SIZE);
    }

    @Test
    void of_leavesOutAnIconOnePixelPastTheContentEdge_andEveryOneAfterIt() {
        PageIconStripLayout layout = PageIconStripLayout.of(LABEL_WIDTH_ENDING_THIRD_ICON_AT_EDGE + 1, 6);

        assertEquals(2, layout.shownIconCount());
    }

    @Test
    void of_showsNoIcons_whenThereAreNoEntries() {
        assertEquals(0, PageIconStripLayout.of(SHORT_LABEL_WIDTH, 0).shownIconCount());
    }

    @Test
    void of_showsNoIcons_whenTheLabelFillsTheRow() {
        int labelFillingTheRow = PageColumn.ROW_CONTENT_RIGHT - PageIconStripLayout.LABEL_LEFT;

        assertEquals(0, PageIconStripLayout.of(labelFillingTheRow, 3).shownIconCount());
    }

}
