package dev.breezes.settlements.presentation.ui.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookScaleTest {

    private static final int GUI_SCALE = 3;

    private static final float TOLERANCE = 1.0E-4F;

    // Leaves the other canvas dimension free to determine the scale
    private static final float ROOMY_CANVAS_SIDE = 5000.0F;

    private static final float SCALE_BETWEEN_BOUNDS = (BookScale.MINIMUM_GROWN_SCALE + BookScale.MAXIMUM_SCALE) / 2;

    private static final int[][] WINDOW_SIZES_IN_DEVICE_PIXELS = {
            {640, 360}, {854, 480}, {1280, 720}, {1920, 1080}, {2560, 1440}, {3840, 2160}, {1720 * 2, 685 * 2}
    };

    @Test
    void forCanvas_fillsTheSharedWidth_whenTheWidthIsReachedFirst() {
        // Arrange: a tall canvas whose width share lands between the bounds
        double canvasWidth = BookScale.OPEN_BOOK_WIDTH * SCALE_BETWEEN_BOUNDS / BookScale.CANVAS_SHARE;

        // Act
        float scale = BookScale.forCanvas(canvasWidth, ROOMY_CANVAS_SIDE);

        // Assert: sizing to the height would exceed the target width share
        assertEquals(SCALE_BETWEEN_BOUNDS, scale, TOLERANCE);
    }

    @Test
    void forCanvas_fillsTheSharedHeight_whenTheHeightIsReachedFirst() {
        // Arrange: a wide canvas whose height share lands between the bounds
        double canvasHeight = BookScale.OPEN_BOOK_HEIGHT * SCALE_BETWEEN_BOUNDS / BookScale.CANVAS_SHARE;

        // Act
        float scale = BookScale.forCanvas(ROOMY_CANVAS_SIDE, canvasHeight);

        // Assert: sizing to the width would exceed the target height share
        assertEquals(SCALE_BETWEEN_BOUNDS, scale, TOLERANCE);
    }

    @Test
    void forCanvas_neverExceedsTheMaximum() {
        // Act
        float scale = BookScale.forCanvas(100_000.0, 100_000.0);

        // Assert: the maximum keeps the book from growing indefinitely as the canvas grows
        assertEquals(BookScale.MAXIMUM_SCALE, scale);
    }

    @Test
    void forCanvas_staysAtTheMinimum_onACanvasThatFitsOnlyTheBoardsAtIt() {
        // Arrange: the boards fit exactly at the minimum, the strap doesn't, and the target share would shrink the book
        double canvasWidth = BookScale.OPEN_BOARDS_WIDTH * BookScale.MINIMUM_GROWN_SCALE;

        // Act
        float scale = BookScale.forCanvas(canvasWidth, ROOMY_CANVAS_SIDE);

        // Assert: the minimum keeps the book readable where the share would shrink it, and the strap may overhang
        assertEquals(BookScale.MINIMUM_GROWN_SCALE, scale, TOLERANCE);
    }

    @Test
    void forCanvas_shrinksBelowTheMinimum_onACanvasNarrowerThanTheBoards() {
        // Arrange
        double canvasWidth = BookScale.OPEN_BOARDS_WIDTH * BookScale.MINIMUM_GROWN_SCALE * 0.75;

        // Act
        float scale = BookScale.forCanvas(canvasWidth, ROOMY_CANVAS_SIDE);

        // Assert: fitting the reference board width preserves room for the boards while allowing strap overhang
        assertTrue(scale < BookScale.MINIMUM_GROWN_SCALE);
        assertEquals(canvasWidth, BookScale.OPEN_BOARDS_WIDTH * scale, canvasWidth * TOLERANCE);
    }

    @Test
    void forCanvas_shrinksBelowTheMinimum_onACanvasShorterThanTheBook() {
        // Arrange
        double canvasHeight = BookScale.OPEN_BOOK_HEIGHT * BookScale.MINIMUM_GROWN_SCALE * 0.5;

        // Act
        float scale = BookScale.forCanvas(ROOMY_CANVAS_SIDE, canvasHeight);

        // Assert: fitting the reference height uses the available height without exceeding the canvas
        assertEquals(canvasHeight, BookScale.OPEN_BOOK_HEIGHT * scale, canvasHeight * TOLERANCE);
    }

    @Test
    void forCanvas_neverShrinksTheBookOnScreen_asTheGuiScaleRises() {
        for (int[] window : WINDOW_SIZES_IN_DEVICE_PIXELS) {
            double previousDeviceScale = 0.0;
            for (int guiScale = 1; guiScale <= 6; guiScale++) {
                // Act
                float scale = BookScale.forCanvas((double) window[0] / guiScale, (double) window[1] / guiScale);
                double deviceScale = guiScale * (double) scale;

                // Assert: raising the GUI scale must not make the book harder to read
                assertTrue(deviceScale >= previousDeviceScale - TOLERANCE,
                        "GUI scale " + guiScale + " shrank the book in a " + window[0] + "x" + window[1] + " window");
                previousDeviceScale = deviceScale;
            }
        }
    }

    @Test
    void texelsPerGuiPixel_roundsAFractionalProductUp() {
        // Arrange: a product barely above a whole number distinguishes rounding up from rounding to nearest
        float slightlyLarger = 1.01F;

        // Act
        int texels = BookScale.texelsPerGuiPixel(GUI_SCALE, slightlyLarger);

        // Assert: rounding down or to nearest would leave text blurred by upscaling
        assertEquals(GUI_SCALE + 1, texels);
    }

    @Test
    void texelsPerGuiPixel_leavesAnExactProductAlone() {
        // Arrange
        float twice = 2.0F;

        // Act
        int texels = BookScale.texelsPerGuiPixel(GUI_SCALE, twice);

        // Assert: rounding an exact product up would waste a texel per pixel
        assertEquals(2 * GUI_SCALE, texels);
    }

    @Test
    void texelsPerGuiPixel_leavesAWholeProductAlone_whenTheFloatScaleOvershootsIt() {
        // Arrange: four thirds as a float lands just above 4/3, so its product with 3 lands just above 4
        float fourThirds = 4.0F / 3.0F;

        // Act
        int texels = BookScale.texelsPerGuiPixel(GUI_SCALE, fourThirds);

        // Assert: counting the float's overshoot would cost a whole texel per pixel, over half again the texture area
        assertEquals(4, texels);
    }

}
