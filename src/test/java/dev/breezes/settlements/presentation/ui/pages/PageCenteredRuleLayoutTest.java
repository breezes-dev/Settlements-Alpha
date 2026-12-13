package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageCenteredRuleLayoutTest {

    /**
     * A label width far narrower than the row, so both rules have room.
     */
    private static final int SHORT_LABEL_WIDTH = 41;

    /**
     * The exclusive right edge of the label's ink, which stops one pixel before its measured width.
     */
    private static int inkRightOf(PageCenteredRuleLayout layout, int labelWidth) {
        return layout.labelLeft() + labelWidth - 1;
    }

    @Test
    void of_centersThePairInTheRow_givingAnOddLeftoverPixelToTheRight() {
        // Arrange: neighboring widths leave an even and an odd amount of room around the pair
        Set<Integer> rightSpaceMinusLeftSpace = new HashSet<>();

        // Act
        for (int labelWidth = SHORT_LABEL_WIDTH; labelWidth <= SHORT_LABEL_WIDTH + 1; labelWidth++) {
            PageCenteredRuleLayout layout = PageCenteredRuleLayout.of(labelWidth);
            int spaceLeft = layout.glyphLeft() - PageCenteredRuleLayout.LEFT;
            int spaceRight = PageColumn.ROW_CONTENT_RIGHT - inkRightOf(layout, labelWidth);
            rightSpaceMinusLeftSpace.add(spaceRight - spaceLeft);
        }

        // Assert
        assertEquals(Set.of(0, 1), rightSpaceMinusLeftSpace);
    }

    @Test
    void of_placesTheLabelPastTheGlyph() {
        PageCenteredRuleLayout layout = PageCenteredRuleLayout.of(SHORT_LABEL_WIDTH);

        assertTrue(layout.labelLeft() >= layout.glyphLeft() + PageRuleGlyph.SIZE);
    }

    @Test
    void of_leavesTheSameGapBetweenEachRuleAndThePair() {
        PageCenteredRuleLayout layout = PageCenteredRuleLayout.of(SHORT_LABEL_WIDTH);

        int leftGap = layout.glyphLeft() - layout.leftRuleRight();
        int rightGap = layout.rightRuleLeft() - inkRightOf(layout, SHORT_LABEL_WIDTH);
        assertTrue(leftGap > 0);
        assertEquals(leftGap, rightGap);
    }

    @Test
    void of_drawsEachRule_exactlyWhenItHasAtLeastOnePixel() {
        // Odd leftovers among these widths give one side a pixel the other lacks
        for (int labelWidth = 1; labelWidth <= PageCenteredRuleLayout.LABEL_ROOM; labelWidth++) {
            PageCenteredRuleLayout layout = PageCenteredRuleLayout.of(labelWidth);

            assertEquals(layout.leftRuleRight() - PageCenteredRuleLayout.LEFT >= 1, layout.hasLeftRule(),
                    "Label width " + labelWidth);
            assertEquals(PageColumn.ROW_CONTENT_RIGHT - layout.rightRuleLeft() >= 1, layout.hasRightRule(),
                    "Label width " + labelWidth);
        }
    }

    @Test
    void of_drawsNoRule_whenTheLabelFillsItsRoom() {
        PageCenteredRuleLayout layout = PageCenteredRuleLayout.of(PageCenteredRuleLayout.LABEL_ROOM);

        assertFalse(layout.hasLeftRule());
        assertFalse(layout.hasRightRule());
    }

    @Test
    void theLabelRoom_leavesTheLongestAllowedPairInsideTheRow() {
        PageCenteredRuleLayout layout = PageCenteredRuleLayout.of(PageCenteredRuleLayout.LABEL_ROOM);

        assertTrue(layout.glyphLeft() >= PageCenteredRuleLayout.LEFT);
        assertTrue(layout.labelLeft() + PageCenteredRuleLayout.LABEL_ROOM <= PageColumn.ROW_CONTENT_RIGHT);
    }

}
