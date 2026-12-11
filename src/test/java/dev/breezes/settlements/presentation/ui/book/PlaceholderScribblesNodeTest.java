package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderScribblesNodeTest {

    /**
     * A starting y-coordinate where scribbles would reach the turn row at full column height.
     */
    private static final int FIRST_LINE_TOP = 19;

    @Test
    void layOutScribbles_leaveTheTurnRowClear_whenTheColumnStopsAboveIt() {
        // Arrange
        Random random = new Random(1L);

        // Act
        int[] pixels = PlaceholderScribblesNode.layOutScribbles(FIRST_LINE_TOP, PageColumn.BOTTOM_ABOVE_TURN_ROW,
                random);

        // Assert: using the full column would put a line in the turn row
        assertTrue(pixels.length > 0, "No scribbles were laid out");
        for (int packedPixel : pixels) {
            int y = packedPixel & 0xFFFF;
            assertTrue(y < PageColumn.BOTTOM_ABOVE_TURN_ROW, "A scribble reaches y " + y);
        }
    }

}
