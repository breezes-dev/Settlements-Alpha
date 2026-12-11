package dev.breezes.settlements.presentation.ui.book;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Sizing rules for the villager book in the GUI.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BookScale {

    /**
     * The reference width of the open book in GUI pixels at scale 1 before tilt, including room for the strap.
     */
    static final float OPEN_BOOK_WIDTH = 432.0F;

    /**
     * The reference height of the open book in GUI pixels at scale 1 before tilt.
     */
    static final float OPEN_BOOK_HEIGHT = 234.0F;

    /**
     * The reference width for fitting the open boards before tilt, in GUI pixels at scale 1. Excludes the strap.
     */
    static final float OPEN_BOARDS_WIDTH = 426.0F;

    /**
     * The target share of the canvas along the dimension that limits growth.
     */
    static final float CANVAS_SHARE = 0.5F;

    /**
     * The minimum multiplier before fitting the book to the canvas.
     */
    static final float MINIMUM_GROWN_SCALE = 1.0F;

    /**
     * The maximum book size multiplier.
     */
    static final float MAXIMUM_SCALE = 1.5F;

    /**
     * The book size multiplier for the canvas. Uses the smaller multiplier needed to fill {@link #CANVAS_SHARE} of the
     * canvas width or height, clamped to {@link #MINIMUM_GROWN_SCALE} through {@link #MAXIMUM_SCALE}, inclusive.
     * Reduces the multiplier further to fit the reference board width and book height, allowing the strap to overhang.
     * Allocates nothing.
     *
     * @param canvasWidth  the positive, finite GUI width in GUI pixels before rounding
     * @param canvasHeight the positive, finite GUI height in GUI pixels before rounding
     */
    static float forCanvas(double canvasWidth, double canvasHeight) {
        double sharedWidthScale = canvasWidth * CANVAS_SHARE / OPEN_BOOK_WIDTH;
        double sharedHeightScale = canvasHeight * CANVAS_SHARE / OPEN_BOOK_HEIGHT;
        double grownScale = Math.max(MINIMUM_GROWN_SCALE, Math.min(MAXIMUM_SCALE, Math.min(sharedWidthScale, sharedHeightScale)));
        double fittingScale = Math.min(canvasWidth / OPEN_BOARDS_WIDTH, canvasHeight / OPEN_BOOK_HEIGHT);
        return (float) Math.min(grownScale, fittingScale);
    }

    /**
     * The GUI scale multiplied by the book's size multiplier, rounded up to whole texels per GUI pixel. A product less
     * than 0.0001 above a whole number counts as that number.
     *
     * @param guiScale  the window's GUI scale, at least 1
     * @param bookScale the positive book size multiplier
     */
    static int texelsPerGuiPixel(double guiScale, float bookScale) {
        // Round up to preserve text detail at the scaled device resolution
        // A float scale such as 4/3 overshoots a whole product slightly, which must not cost a whole texel more
        return (int) Math.ceil(guiScale * bookScale - 1.0E-4);
    }

}
