package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RibbonLayoutTest {

    /**
     * The back board's fore-edge in right-block coordinates.
     */
    private static final float BOARD_FORE_EDGE_X = 172.0F;
    private static final float BOARD_HEAD_EDGE_Y = 106.0F;
    private static final float BOARD_TAIL_EDGE_Y = -BOARD_HEAD_EDGE_Y;
    private static final int RIGHT_BLOCK_DEPTH = BookFrames.PAPER_DEPTH / 2;
    private static final int RIBBON_COUNT = 3;
    /**
     * The ribbon glyph sprites' size in GUI px.
     */
    private static final int GLYPH_SIZE = 8;
    private static final float POSITION_TOLERANCE = 1.0e-4F;

    private static final int BAND_LENGTH = RibbonLayout.bandLength(BOARD_FORE_EDGE_X);

    @Test
    void placeRibbons_makeTheCurrentChaptersRibbonTheOnlyCurrentOne() {
        for (int currentChapterIndex = 0; currentChapterIndex < RIBBON_COUNT; currentChapterIndex++) {
            // Act
            List<RibbonLayout.Placement> ribbons = placeAt(currentChapterIndex, new BookPose());

            // Assert: a current ribbon on the wrong chapter, or two, misnames the open chapter
            for (int chapterIndex = 0; chapterIndex < RIBBON_COUNT; chapterIndex++) {
                assertEquals(chapterIndex == currentChapterIndex, ribbons.get(chapterIndex).isCurrent(),
                        "Ribbon " + chapterIndex + " with chapter " + currentChapterIndex + " current");
            }
        }
    }

    @Test
    void placeRibbons_refuse_whenNoRibbonIsTheCurrentOne() {
        // Arrange
        List<RibbonLayout.Placement> placements = newPlacements(RIBBON_COUNT);

        // Act and assert: an out-of-range chapter would leave no red ribbon to mark the open chapter
        assertThrows(IndexOutOfBoundsException.class, () -> RibbonLayout.placeRibbons(RIBBON_COUNT,
                BOARD_FORE_EDGE_X, BOARD_HEAD_EDGE_Y, RIGHT_BLOCK_DEPTH, new BookPose(), placements));
        assertThrows(IndexOutOfBoundsException.class, () -> RibbonLayout.placeRibbons(-1, BOARD_FORE_EDGE_X,
                BOARD_HEAD_EDGE_Y, RIGHT_BLOCK_DEPTH, new BookPose(), placements));
    }

    @Test
    void placeRibbons_stackDownFromTheHeadInReadingOrderAtOnePitch_withoutOverlapping() {
        // Act
        List<RibbonLayout.Placement> ribbons = placeAt(0, new BookPose());

        // Assert
        float pitch = topY(ribbons, 0) - topY(ribbons, 1);
        assertTrue(topY(ribbons, 0) < BOARD_HEAD_EDGE_Y, "The first ribbon starts above the boards");
        // A smaller pitch would overlap adjacent painted surfaces
        assertTrue(pitch >= RibbonLayout.SURFACE_HEIGHT, "Ribbons overlap");
        // Uneven or reversed spacing would put ribbons outside their rows in reading order
        for (int chapterIndex = 1; chapterIndex < RIBBON_COUNT; chapterIndex++) {
            assertEquals(pitch, topY(ribbons, chapterIndex - 1) - topY(ribbons, chapterIndex), POSITION_TOLERANCE,
                    "Ribbon " + chapterIndex);
        }
    }

    @Test
    void placeRibbons_hangEveryChaptersRibbonOnTheBackBoard() {
        // Arrange
        int chapterCount = BookChapter.values().length;
        List<RibbonLayout.Placement> ribbons = newPlacements(chapterCount);

        // Act
        RibbonLayout.placeRibbons(0, BOARD_FORE_EDGE_X, BOARD_HEAD_EDGE_Y, RIGHT_BLOCK_DEPTH, new BookPose(),
                ribbons);

        // Assert: a chapter added past the fore-edge's room hangs its ribbon, or its shadow, off the board's tail
        for (int chapterIndex = 0; chapterIndex < chapterCount; chapterIndex++) {
            PaperBlockSurface surface = ribbons.get(chapterIndex).getSurface();
            String message = "Ribbon " + chapterIndex + " of " + chapterCount;
            assertTrue(surface.getTopY() <= BOARD_HEAD_EDGE_Y, message + " starts above the board");
            assertTrue(surface.getTopY() - surface.getHeight() >= BOARD_TAIL_EDGE_Y, message + " ends below the board");
        }
    }

    @Test
    void placeRibbons_layTheCurrentRibbonOnTheRightPage_andRootTheOthersUnderIt() {
        // Act
        List<RibbonLayout.Placement> ribbons = placeAt(1, new BookPose());

        // Assert: a current ribbon under the page loses its root and shadow, and another above the page covers it
        for (RibbonLayout.Placement ribbon : ribbons) {
            PaperBlockSurface surface = ribbon.getSurface();
            assertEquals(PageSide.RIGHT, surface.getSide());
            if (ribbon.isCurrent()) {
                assertTrue(surface.getZ() > RIGHT_BLOCK_DEPTH && surface.getZ() < RIGHT_BLOCK_DEPTH + 1.0F,
                        "The current ribbon lies off the page");
            } else {
                assertTrue(surface.getZ() < RIGHT_BLOCK_DEPTH && surface.getZ() > RIGHT_BLOCK_DEPTH - 1.0F,
                        "Another ribbon lies off the sheet under the page");
            }
        }
    }

    @Test
    void placeRibbons_reachTheCurrentTailPastTheBoardsForeEdge_andRestTheOthersShorter() {
        // Arrange
        float readingFieldEndX = PaperBlock.gutterEnd(new BookPose().getOpenness()) + BookPage.WIDTH
                - BookPage.READING_FIELD_EDGE_INSET;

        // Act
        List<RibbonLayout.Placement> ribbons = placeAt(1, new BookPose());

        // Assert: a current ribbon reaching into the reading field covers text, a tail inside the board hides, and
        // another ribbon at full length can't extend on hover
        RibbonLayout.Placement current = ribbons.get(1);
        assertTrue(current.getSurface().getGutterSideX() >= readingFieldEndX,
                "The current ribbon covers the reading field");
        assertTrue(tailEndX(current) > BOARD_FORE_EDGE_X, "The current ribbon's tail stays inside the board");
        for (RibbonLayout.Placement other : List.of(ribbons.get(0), ribbons.get(2))) {
            assertTrue(tailEndX(other) < tailEndX(current), "Another ribbon rests as long as the current one");
            assertTrue(tailEndX(other) > BOARD_FORE_EDGE_X, "Another ribbon's tail stays inside the board");
        }
    }

    @Test
    void tuck_isHowFarAnotherRibbonSlidesOutToReachTheCurrentRibbonsRest() {
        // Act
        List<RibbonLayout.Placement> ribbons = placeAt(1, new BookPose());

        // Assert: a hovered ribbon that slides short or past the current one's length reaches a length no ribbon has
        RibbonLayout.Placement current = ribbons.get(1);
        for (RibbonLayout.Placement other : List.of(ribbons.get(0), ribbons.get(2))) {
            assertEquals(tailEndX(current), tailEndX(other) + RibbonLayout.TUCK, POSITION_TOLERANCE);
        }
    }

    @Test
    void placeRibbons_carryTheGlyphPastTheBoardsForeEdge_onTheCurrentRibbon() {
        // Act
        RibbonLayout.Placement current = placeAt(0, new BookPose()).getFirst();

        // Assert: a glyph over the board's edge is half hidden by the paper's fan
        assertTrue(current.getSurface().getGutterSideX() + RibbonLayout.glyphLeftColumn(BOARD_FORE_EDGE_X)
                >= BOARD_FORE_EDGE_X);
    }

    @Test
    void placeRibbons_retractEveryTailUnderTheRightPage_whenIn() {
        // Arrange
        float pageForeEdgeX = PaperBlock.gutterEnd(openWithRibbonsIn().getOpenness()) + BookPage.WIDTH;

        // Act
        List<RibbonLayout.Placement> ribbons = placeAt(0, openWithRibbonsIn());

        // Assert: a tail left past the fore-edge shows on the shut book, and a current ribbon left on the page drags
        // its root across the text
        for (RibbonLayout.Placement ribbon : ribbons) {
            String message = ribbon.isCurrent() ? "The current ribbon" : "Another ribbon";
            assertTrue(tailOutlineEndX(ribbon) <= pageForeEdgeX, message + " pokes out past the fore-edge");
            assertTrue(ribbon.getSurface().getZ() < RIGHT_BLOCK_DEPTH, message + " lies over the page");
        }
    }

    @Test
    void placeRibbons_slideTheCurrentRibbonUnderThePage_untilFullyOut() {
        // Act
        List<RibbonLayout.Placement> ribbons = placeAt(0, openWithRibbonsHalfOut());

        // Assert: a current ribbon sliding over the page drags its root across the text
        assertTrue(ribbons.getFirst().getSurface().getZ() < RIGHT_BLOCK_DEPTH);
    }

    @Test
    void bandEndColumn_forksTheTailSymmetrically_withTheOuterRowsLongest() {
        // Act and assert: a lopsided fork, or one that reaches past the band's length, mismatches the tail's two tips
        int lastRow = RibbonLayout.BAND_HEIGHT - 1;
        assertEquals(BAND_LENGTH, RibbonLayout.bandEndColumn(0, BAND_LENGTH));
        assertEquals(BAND_LENGTH, RibbonLayout.bandEndColumn(lastRow, BAND_LENGTH));
        for (int row = 0; row <= lastRow; row++) {
            assertEquals(RibbonLayout.bandEndColumn(row, BAND_LENGTH),
                    RibbonLayout.bandEndColumn(lastRow - row, BAND_LENGTH), "Row " + row);
        }
        // From each tip in toward the middle, the fork never reaches farther
        for (int row = 1; row <= lastRow / 2; row++) {
            assertTrue(RibbonLayout.bandEndColumn(row, BAND_LENGTH) <= RibbonLayout.bandEndColumn(row - 1, BAND_LENGTH),
                    "Row " + row);
        }
        assertTrue(RibbonLayout.bandEndColumn(lastRow / 2, BAND_LENGTH) < BAND_LENGTH, "The tail has no fork");
    }

    @Test
    void ribbonPaint_fitsItsSurface_withRoomForTheShadow() {
        // Arrange: the shadow is the paint moved a cell right and down, so it needs the surface's last column and row
        int surfaceWidth = RibbonLayout.surfaceWidth(BAND_LENGTH);

        for (int row = -1; row <= RibbonLayout.SURFACE_HEIGHT; row++) {
            for (int column = -1; column <= surfaceWidth; column++) {
                // Act
                boolean painted = RibbonLayout.isBandCell(column, row, BAND_LENGTH)
                        || RibbonLayout.isOutlineCell(column, row, BAND_LENGTH);

                // Assert: paint or shadow past the surface's edge is cut off
                if (painted) {
                    String message = "Cell (" + column + ", " + row + ")";
                    assertTrue(column >= 0 && column < surfaceWidth - 1, message + " leaves no column for its shadow");
                    assertTrue(row >= 0 && row < RibbonLayout.SURFACE_HEIGHT - 1, message + " leaves no row for its shadow");
                }
            }
        }
    }

    @Test
    void glyph_liesOnTheBandAheadOfTheFork() {
        // Arrange
        int glyphLeft = RibbonLayout.glyphLeftColumn(BOARD_FORE_EDGE_X);

        for (int row = RibbonLayout.GLYPH_TOP_ROW; row < RibbonLayout.GLYPH_TOP_ROW + GLYPH_SIZE; row++) {
            for (int column = glyphLeft; column < glyphLeft + GLYPH_SIZE; column++) {
                // Act and assert: the glyph needs cloth behind it to avoid the outline and the fork notch
                assertTrue(RibbonLayout.isBandCell(column, row, BAND_LENGTH), "Cell (" + column + ", " + row + ")");
            }
        }
    }

    @Test
    void placeRibbons_placedAgainInPlace_matchAFreshPlacement() {
        // Arrange
        List<RibbonLayout.Placement> reused = newPlacements(RIBBON_COUNT);
        RibbonLayout.placeRibbons(0, BOARD_FORE_EDGE_X, BOARD_HEAD_EDGE_Y, RIGHT_BLOCK_DEPTH, openWithRibbonsIn(),
                reused);
        List<RibbonLayout.Placement> fresh = placeAt(1, new BookPose());

        // Act
        RibbonLayout.placeRibbons(1, BOARD_FORE_EDGE_X, BOARD_HEAD_EDGE_Y, RIGHT_BLOCK_DEPTH, new BookPose(), reused);

        // Assert: a value left from the earlier placement draws a ribbon of the chapter or pose the book has left
        for (int chapterIndex = 0; chapterIndex < RIBBON_COUNT; chapterIndex++) {
            String message = "Ribbon " + chapterIndex;
            PaperBlockSurface reusedSurface = reused.get(chapterIndex).getSurface();
            PaperBlockSurface freshSurface = fresh.get(chapterIndex).getSurface();
            assertEquals(fresh.get(chapterIndex).isCurrent(), reused.get(chapterIndex).isCurrent(), message);
            assertEquals(freshSurface.getSide(), reusedSurface.getSide(), message);
            assertEquals(freshSurface.getGutterSideX(), reusedSurface.getGutterSideX(), message);
            assertEquals(freshSurface.getTopY(), reusedSurface.getTopY(), message);
            assertEquals(freshSurface.getZ(), reusedSurface.getZ(), message);
            assertEquals(freshSurface.getWidth(), reusedSurface.getWidth(), message);
            assertEquals(freshSurface.getHeight(), reusedSurface.getHeight(), message);
        }
    }

    /**
     * Fresh ribbon placements for the test chapters.
     */
    private static List<RibbonLayout.Placement> placeAt(int currentChapterIndex, BookPose pose) {
        List<RibbonLayout.Placement> placements = newPlacements(RIBBON_COUNT);
        RibbonLayout.placeRibbons(currentChapterIndex, BOARD_FORE_EDGE_X, BOARD_HEAD_EDGE_Y, RIGHT_BLOCK_DEPTH, pose,
                placements);
        return placements;
    }

    private static List<RibbonLayout.Placement> newPlacements(int count) {
        return Stream.generate(RibbonLayout.Placement::new).limit(count).toList();
    }

    private static BookPose openWithRibbonsIn() {
        return new BookPose().setRibbonsOut(0.0F);
    }

    private static BookPose openWithRibbonsHalfOut() {
        return new BookPose().setRibbonsOut(0.5F);
    }

    private static float topY(List<RibbonLayout.Placement> ribbons, int chapterIndex) {
        return ribbons.get(chapterIndex).getSurface().getTopY();
    }

    /**
     * Where the band's farthest cell ends, in the right block's frame.
     */
    private static float tailEndX(RibbonLayout.Placement ribbon) {
        return ribbon.getSurface().getGutterSideX() + BAND_LENGTH + 1.0F;
    }

    /**
     * Where the outline past the band's farthest cell ends, in the right block's frame.
     */
    private static float tailOutlineEndX(RibbonLayout.Placement ribbon) {
        return tailEndX(ribbon) + 1.0F;
    }

}
