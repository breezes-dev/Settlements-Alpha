package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Chapter ribbon geometry in GUI pixels, relative to the right paper block. Surface dimensions are fixed for a given
 * board across all chapters and poses.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RibbonLayout {

    static final int BAND_HEIGHT = 16;

    // Two outline rows and a shadow row surround the band
    static final int SURFACE_HEIGHT = BAND_HEIGHT + 3;

    private static final int GLYPH_BELOW_BAND_TOP = 4;

    /**
     * The glyph's top row in surface coordinates.
     */
    static final int GLYPH_TOP_ROW = 1 + GLYPH_BELOW_BAND_TOP;

    private static final int FIRST_BAND_BELOW_BOARD_HEAD_EDGE = 10;

    /**
     * Vertical spacing between ribbons, in GUI pixels. It must accommodate the full surface height to avoid overlap.
     */
    private static final int PITCH = 19;

    /**
     * The extended current band's start, in GUI pixels from the page's gutter edge. Its gutter-side outline must
     * stay outside the reading field.
     */
    private static final int CURRENT_BAND_START_ON_PAGE = 159;

    /**
     * Target overhang past the back board's fore-edge, in GUI pixels, for the fully extended current ribbon with
     * the book fully open.
     */
    private static final int TAIL_PAST_BOARD_FORE_EDGE = 24;

    private static final int FORK_DEPTH = 5;

    /**
     * Inward offset of each fully extended noncurrent ribbon relative to the current ribbon, in GUI pixels. A hovered
     * ribbon slides out by this much.
     */
    static final int TUCK = 4;

    /**
     * Target offset of the glyph past the back board's fore-edge, in GUI pixels, for the fully extended current
     * ribbon with the book fully open.
     */
    private static final int GLYPH_PAST_BOARD_FORE_EDGE = 5;

    /**
     * Inset of the fully retracted band's tips from the right page's fore-edge, in GUI pixels.
     */
    private static final float RETRACTED_TAIL_INSIDE_FORE_EDGE = 1.0F;

    /**
     * Depth offset from the right page in GUI pixels. Keep the ribbon visually flush while separating it from the
     * page in the depth buffer.
     */
    private static final float PAGE_GAP = 0.06F;

    private static final double BAND_MIDDLE_ROW = (BAND_HEIGHT - 1) / 2.0;

    /**
     * The band's length in surface columns, measured from its start to its tail tips with the book fully
     * open and the current ribbon fully extended.
     *
     * @param boardForeEdgeX the x coordinate of the back board's fore-edge
     */
    static int bandLength(float boardForeEdgeX) {
        return Math.round(boardForeEdgeX + TAIL_PAST_BOARD_FORE_EDGE - currentBandStartX(PaperBlock.gutterEnd(1.0F)));
    }

    /**
     * The full surface width in GUI pixels for the given band length.
     */
    static int surfaceWidth(int bandLength) {
        // Two outline columns and a shadow column surround the band
        return bandLength + 3;
    }

    /**
     * The glyph's left column in surface coordinates.
     *
     * @param boardForeEdgeX the x coordinate of the back board's fore-edge
     */
    static int glyphLeftColumn(float boardForeEdgeX) {
        float surfaceLeftX = currentBandStartX(PaperBlock.gutterEnd(1.0F)) - 1.0F;
        return Math.round(boardForeEdgeX + GLYPH_PAST_BOARD_FORE_EDGE - surfaceLeftX);
    }

    /**
     * The inclusive surface column where the given band row ends.
     *
     * @param bandRow the row relative to the top of the band, from 0 through BAND_HEIGHT - 1
     */
    static int bandEndColumn(int bandRow, int bandLength) {
        // Both tips reach the full band length, so the notch tapers symmetrically from the center
        double distanceFromMiddle = Math.abs(bandRow - BAND_MIDDLE_ROW) / BAND_MIDDLE_ROW;
        return bandLength - FORK_DEPTH + (int) Math.round(distanceFromMiddle * FORK_DEPTH);
    }

    /**
     * Returns whether the band covers the given surface cell.
     *
     * @param column the zero-based column toward the fore-edge
     * @param row    the zero-based row toward the foot
     */
    static boolean isBandCell(int column, int row, int bandLength) {
        // Start the band after the first row and column to leave room for the outline
        int bandRow = row - 1;
        return bandRow >= 0 && bandRow < BAND_HEIGHT
                && column >= 1 && column <= bandEndColumn(bandRow, bandLength);
    }

    /**
     * Returns whether a surface cell outside the band shares an edge with a band cell.
     */
    static boolean isOutlineCell(int column, int row, int bandLength) {
        return !isBandCell(column, row, bandLength)
                && (isBandCell(column - 1, row, bandLength) || isBandCell(column + 1, row, bandLength)
                || isBandCell(column, row - 1, bandLength) || isBandCell(column, row + 1, bandLength));
    }

    /**
     * Updates the ribbon placements down the right page's fore-edge in reading order. Only the current ribbon sits
     * above the page, and only when the ribbons are at their resting positions. Valid placements allocate nothing.
     *
     * @param currentChapterIndex the chapter whose ribbon is current, from 0 in reading order
     * @param boardForeEdgeX      the x coordinate of the back board's fore-edge
     * @param boardHeadEdgeY      the y coordinate of the back board's head edge
     * @param rightBlockDepth     the right paper block's depth in GUI pixels
     * @param pose                the book pose for the layout
     * @param destination         a reusable placement for each chapter, in reading order
     * @throws IndexOutOfBoundsException if the destination holds no ribbon for the current chapter
     */
    static void placeRibbons(int currentChapterIndex,
                             float boardForeEdgeX,
                             float boardHeadEdgeY,
                             int rightBlockDepth,
                             @Nonnull BookPose pose,
                             @Nonnull List<Placement> destination) {
        // A plain branch, since a validator's message arguments would allocate on every frame of a motion
        if (currentChapterIndex < 0 || currentChapterIndex >= destination.size()) {
            throw new IndexOutOfBoundsException("No ribbon for chapter " + currentChapterIndex + " among "
                    + destination.size());
        }

        float gutterEnd = PaperBlock.gutterEnd(pose.getOpenness());
        int bandLength = bandLength(boardForeEdgeX);
        float retractedTailEndX = gutterEnd + BookPage.WIDTH - RETRACTED_TAIL_INSIDE_FORE_EDGE;
        for (int chapterIndex = 0; chapterIndex < destination.size(); chapterIndex++) {
            boolean current = chapterIndex == currentChapterIndex;
            float restingSurfaceLeftX = currentBandStartX(gutterEnd) - 1.0F - (current ? 0.0F : TUCK);
            float restingTailEndX = restingSurfaceLeftX + 1.0F + bandLength;
            // Retract from each band's own rest position so all tails reach the same inset at full retraction
            float retraction = (1.0F - pose.getRibbonsOut()) * (restingTailEndX - retractedTailEndX);
            // Keep the moving ribbon below the page so its root cannot sweep across the reading field
            boolean onPage = current && pose.getRibbonsOut() == 1.0F;
            float bandTopY = boardHeadEdgeY - FIRST_BAND_BELOW_BOARD_HEAD_EDGE - PITCH * chapterIndex;
            Placement placement = destination.get(chapterIndex);
            placement.current = current;
            placement.surface.setSide(PageSide.RIGHT)
                    .setGutterSideX(restingSurfaceLeftX - retraction)
                    // Block y increases toward the head, so the outline row puts the surface top above the band
                    .setTopY(bandTopY + 1.0F)
                    .setZ(rightBlockDepth + (onPage ? PAGE_GAP : -PAGE_GAP))
                    .setWidth(surfaceWidth(bandLength))
                    .setHeight(SURFACE_HEIGHT);
        }
    }

    private static float currentBandStartX(float gutterEnd) {
        return gutterEnd + CURRENT_BAND_START_ON_PAGE;
    }

    /**
     * Reusable position for a chapter's ribbon on the right paper block. Starts as a noncurrent ribbon on an empty
     * surface.
     */
    @Getter
    static final class Placement {

        /**
         * Whether this ribbon marks the current chapter.
         */
        private boolean current;

        private final PaperBlockSurface surface = new PaperBlockSurface();

    }

}
