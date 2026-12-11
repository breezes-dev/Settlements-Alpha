package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookFramesTest {

    /**
     * The design's frame: the spine's edges lie this far either side of the gutter, and the boards' inner faces carry
     * the paper.
     */
    private static final float SPINE_HALF_WIDTH = 6.0F;
    private static final float BOARD_INNER_FACE_Z = -6.0F;
    private static final float BOARD_THICKNESS = 2.0F;
    private static final float BOARD_FORE_EDGE_X = 172.0F;
    private static final float BOOK_MIDDLE_Y = 106.0F;
    /**
     * An open page face's gutter edge lies this far from the gutter's line on its block's top, the turning sheets'
     * hinge.
     */
    private static final float PAGE_GUTTER_MARGIN = 2.0F;
    private static final float POSITION_TOLERANCE = 1.0e-4F;

    /**
     * The binding as the design's frame places it, standing in for the model's layer.
     */
    private static final BookBindingGeometry BINDING = BookBindingGeometry.builder()
            .bookPivot(new Vector3f(0.0F, BOOK_MIDDLE_Y, 0.0F))
            .backCoverPivot(new Vector3f(SPINE_HALF_WIDTH, BOOK_MIDDLE_Y, BOARD_INNER_FACE_Z))
            .spinePivot(new Vector3f(SPINE_HALF_WIDTH, BOOK_MIDDLE_Y, BOARD_INNER_FACE_Z))
            .frontCoverPivot(new Vector3f(-SPINE_HALF_WIDTH, BOOK_MIDDLE_Y, BOARD_INNER_FACE_Z))
            .backBoardForeEdgeX(BOARD_FORE_EDGE_X)
            .frontBoardOuterFaceZ(BOARD_INNER_FACE_Z - BOARD_THICKNESS)
            .build();

    /**
     * A screen height standing in for a window's, in GUI px.
     */
    private static final float SCREEN_HEIGHT = 540.0F;
    /**
     * Placement values small enough to keep the book in sight, as a motion moves it.
     */
    private static final float RISE = 0.25F;
    private static final float EXTRA_TILT_DEGREES = 12.0F;
    private static final float ROLL_DEGREES = 5.0F;
    /**
     * A point's distance from the book's center along its width, on the gutter's middle line.
     */
    private static final float ALONG_WIDTH = 50.0F;
    private static final float UNSCALED = 1.0F;
    private static final float ENLARGED = 1.5F;
    private static final float SHRUNK = 0.5F;

    @Test
    void restingPageToBook_keepsEachOpenPageItsMarginFromTheTurningSheetsHinge() {
        double turnRadians = Math.toRadians(BookPose.OPEN_BOARD_TURN_DEGREES);
        for (PageSide side : PageSide.values()) {
            for (int blockDepth = 1; blockDepth < BookFrames.PAPER_DEPTH; blockDepth++) {
                // Arrange: the gutter's line on the block's top, on the page's middle row, just past its gutter edge
                float sign = side == PageSide.RIGHT ? 1.0F : -1.0F;
                float hingePageX = side == PageSide.RIGHT
                        ? -PAGE_GUTTER_MARGIN
                        : BookPage.WIDTH + PAGE_GUTTER_MARGIN;
                double expectedX = sign * (SPINE_HALF_WIDTH - SPINE_HALF_WIDTH * Math.cos(turnRadians)
                        - blockDepth * Math.sin(turnRadians));
                double expectedZ = BOARD_INNER_FACE_Z - SPINE_HALF_WIDTH * Math.sin(turnRadians)
                        + blockDepth * Math.cos(turnRadians);

                // Act
                Matrix4f pageToBook = BookFrames.restingPageToBook(BINDING, new BookPose(), side, blockDepth,
                        new Matrix4f());
                Vector3f hinge = pageToBook.transformPosition(hingePageX, BookPage.HEIGHT / 2.0F, 0.0F, new Vector3f());

                // Assert: a board turned the wrong way, about a pivot off the spine's edge, a depth measured from the
                // wrong face, or a block still slid back while open moves this point off the hinge the turning sheets
                // swing about
                assertEquals(expectedX, hinge.x, POSITION_TOLERANCE, side + " block, depth " + blockDepth);
                assertEquals(BOOK_MIDDLE_Y, hinge.y, POSITION_TOLERANCE, side + " block, depth " + blockDepth);
                assertEquals(expectedZ, hinge.z, POSITION_TOLERANCE, side + " block, depth " + blockDepth);
            }
        }
    }

    @Test
    void restingPageToBook_bringsEachOpenPagesForeEdgeTowardTheReader() {
        for (PageSide side : PageSide.values()) {
            // Arrange: the page's gutter and fore-edge on its middle row
            float gutterPageX = side == PageSide.RIGHT ? 0.0F : BookPage.WIDTH;
            float foreEdgePageX = side == PageSide.RIGHT ? BookPage.WIDTH : 0.0F;
            Matrix4f pageToBook = BookFrames.restingPageToBook(BINDING, new BookPose(), side,
                    BookFrames.PAPER_DEPTH / 2, new Matrix4f());

            // Act
            float middleRowPageY = BookPage.HEIGHT / 2.0F;
            Vector3f gutter = pageToBook.transformPosition(gutterPageX, middleRowPageY, 0.0F, new Vector3f());
            Vector3f foreEdge = pageToBook.transformPosition(foreEdgePageX, middleRowPageY, 0.0F, new Vector3f());

            // Assert: a board turned the wrong way opens the book into a ridge instead of a V
            assertTrue(foreEdge.z > gutter.z, side + " page's fore-edge lies behind its gutter");
        }
    }

    @Test
    void restingPageToBook_laysTheShutBooksPagesFaceToFace() {
        for (int leftBlockDepth = 1; leftBlockDepth < BookFrames.PAPER_DEPTH; leftBlockDepth++) {
            // Arrange
            Matrix4f leftPageToBook = BookFrames.restingPageToBook(BINDING, shutAndFastened(), PageSide.LEFT,
                    leftBlockDepth, new Matrix4f());
            Matrix4f rightPageToBook = BookFrames.restingPageToBook(BINDING, shutAndFastened(), PageSide.RIGHT,
                    BookFrames.PAPER_DEPTH - leftBlockDepth, new Matrix4f());

            for (int corner = 0; corner < 4; corner++) {
                float rightPageX = corner % 2 == 0 ? 0.0F : BookPage.WIDTH;
                float pageY = corner < 2 ? 0.0F : BookPage.HEIGHT;

                // Act: the left page's corner that shuts onto this corner of the right page, gutter on gutter
                Vector3f onLeftPage = leftPageToBook.transformPosition(BookPage.WIDTH - rightPageX, pageY, 0.0F,
                        new Vector3f());
                Vector3f onRightPage = rightPageToBook.transformPosition(rightPageX, pageY, 0.0F, new Vector3f());

                // Assert: a front cover shut onto the wrong side, a block slid back on one side only, or a depth split
                // that loses or gains paper leaves the shut pages apart, crossed, or offset
                String message = "left block depth " + leftBlockDepth + ", corner " + corner;
                assertEquals(onRightPage.x, onLeftPage.x, POSITION_TOLERANCE, message);
                assertEquals(onRightPage.y, onLeftPage.y, POSITION_TOLERANCE, message);
                assertEquals(onRightPage.z, onLeftPage.z, POSITION_TOLERANCE, message);
            }
        }
    }

    @Test
    void coverToBook_laysTheShutFrontCoverThePapersDepthAboveTheBackCover() {
        // Arrange: a point on the front board's inner face, partway to its fore-edge
        Vector3f onFrontBoard = new Vector3f(-BOARD_FORE_EDGE_X / 2.0F, BOOK_MIDDLE_Y, BOARD_INNER_FACE_Z);

        // Act
        BookFrames.coverToBook(BINDING, shutAndFastened(), PageSide.LEFT, new Matrix4f()).transformPosition(onFrontBoard);

        // Assert: a spine turned the wrong way, or a front cover turned about the wrong pivot or parent, shuts the
        // front board anywhere but over the back board with the paper between them
        assertEquals(BOARD_FORE_EDGE_X / 2.0F, onFrontBoard.x, POSITION_TOLERANCE);
        assertEquals(BOARD_INNER_FACE_Z + BookFrames.PAPER_DEPTH, onFrontBoard.z, POSITION_TOLERANCE);
    }

    @Test
    void coverPlateToBook_facesTheReaderUprightOnlyOnTheShutBook() {
        // Arrange
        Matrix4f shutPlateToBook = BookFrames.coverPlateToBook(BINDING, shutAndFastened(), new Matrix4f());
        Matrix4f openPlateToBook = BookFrames.coverPlateToBook(BINDING, new BookPose(), new Matrix4f());

        // Act
        Vector3f shutFaceNormal = shutPlateToBook.transformDirection(0.0F, 0.0F, 1.0F, new Vector3f());
        Vector3f shutReadingDirection = shutPlateToBook.transformDirection(1.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f shutDownward = shutPlateToBook.transformDirection(0.0F, 1.0F, 0.0F, new Vector3f());
        Vector3f shutCorner = shutPlateToBook.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f openFaceNormal = openPlateToBook.transformDirection(0.0F, 0.0F, 1.0F, new Vector3f());

        // Assert: a plate on the cover's inside, mirrored, or upside down shows the reader no name, or a reversed one
        assertTrue(shutFaceNormal.z > 0.0F, "The shut book's plate faces away from the reader");
        assertTrue(shutReadingDirection.x > 0.0F, "The shut book's plate reads right to left");
        assertTrue(shutDownward.y < 0.0F, "The shut book's plate stands upside down");
        assertTrue(shutCorner.z > BOARD_INNER_FACE_Z + BookFrames.PAPER_DEPTH + BOARD_THICKNESS,
                "The shut book's plate lies under the front board's outer face");
        assertTrue(openFaceNormal.z < 0.0F, "The open book's plate faces the reader");
    }

    @Test
    void bookToScene_putsTheOpenGuttersMiddleOnTheScreensCenter() {
        // Act
        Vector3f center = BookFrames.bookToScene(BINDING, new BookPose(), SCREEN_HEIGHT, UNSCALED, new Matrix4f())
                .transformPosition(0.0F, BOOK_MIDDLE_Y, 0.0F, new Vector3f());

        // Assert: pitching about another point, or moving the book after pitching it, shifts the open book off center
        assertEquals(0.0F, center.x, POSITION_TOLERANCE);
        assertEquals(0.0F, center.y, POSITION_TOLERANCE);
        assertEquals(0.0F, center.z, POSITION_TOLERANCE);
    }

    @Test
    void bookToScene_scalesTheBookAboutItsCenter() {
        // Arrange: a point off the center along every axis, since the pitch mixes y and z
        float offCenterY = BOOK_MIDDLE_Y + ALONG_WIDTH;
        float offCenterZ = ALONG_WIDTH;
        Vector3f unscaledPoint = BookFrames.bookToScene(BINDING, new BookPose(), SCREEN_HEIGHT, UNSCALED,
                new Matrix4f()).transformPosition(ALONG_WIDTH, offCenterY, offCenterZ, new Vector3f());
        Matrix4f enlarged = BookFrames.bookToScene(BINDING, new BookPose(), SCREEN_HEIGHT, ENLARGED, new Matrix4f());

        // Act
        Vector3f center = enlarged.transformPosition(0.0F, BOOK_MIDDLE_Y, 0.0F, new Vector3f());
        Vector3f point = enlarged.transformPosition(ALONG_WIDTH, offCenterY, offCenterZ, new Vector3f());

        // Assert: the pivot must stay fixed, and offsets from it must grow in proportion to the scale
        assertEquals(0.0F, center.length(), POSITION_TOLERANCE);
        assertEquals(unscaledPoint.x * ENLARGED, point.x, POSITION_TOLERANCE);
        assertEquals(unscaledPoint.y * ENLARGED, point.y, POSITION_TOLERANCE);
        assertEquals(unscaledPoint.z * ENLARGED, point.z, POSITION_TOLERANCE);
    }

    @Test
    void bookToScene_scalesTheShutBookAboutItsCenterToo() {
        // Arrange
        float shutBoardsMiddleX = (SPINE_HALF_WIDTH + BOARD_FORE_EDGE_X) / 2.0F;
        float shutPaperMiddleZ = BOARD_INNER_FACE_Z + BookFrames.PAPER_DEPTH / 2.0F;

        // Act
        Vector3f center = BookFrames.bookToScene(BINDING, shutAndFastened(), SCREEN_HEIGHT, ENLARGED, new Matrix4f())
                .transformPosition(shutBoardsMiddleX, BOOK_MIDDLE_Y, shutPaperMiddleZ, new Vector3f());

        // Assert
        assertEquals(0.0F, center.length(), POSITION_TOLERANCE);
    }

    @Test
    void bookToScene_carriesAnEnlargedBookDownInProportion_whenItsRiseIsBelowRest() {
        // Arrange
        BookPose below = new BookPose().setRise(-RISE);

        // Act
        float unscaledY = BookFrames.bookToScene(BINDING, below, SCREEN_HEIGHT, UNSCALED, new Matrix4f())
                .transformPosition(0.0F, BOOK_MIDDLE_Y, 0.0F, new Vector3f()).y;
        float enlargedY = BookFrames.bookToScene(BINDING, below, SCREEN_HEIGHT, ENLARGED, new Matrix4f())
                .transformPosition(0.0F, BOOK_MIDDLE_Y, 0.0F, new Vector3f()).y;
        float shrunkY = BookFrames.bookToScene(BINDING, below, SCREEN_HEIGHT, SHRUNK, new Matrix4f())
                .transformPosition(0.0F, BOOK_MIDDLE_Y, 0.0F, new Vector3f()).y;

        // Assert: a larger book reaches farther by its scale, so a travel grown by less, or by a fixed amount, leaves
        // a large book in sight as it starts, and a smaller one can keep the same travel
        assertEquals(unscaledY * ENLARGED, enlargedY, POSITION_TOLERANCE);
        assertEquals(unscaledY, shrunkY, POSITION_TOLERANCE);
    }

    @Test
    void bookToScene_putsTheShutBoardsMiddleOnTheScreensCenter() {
        // Arrange: the middle of the shut back board's span, midway between the shut boards' inner faces
        float shutBoardsMiddleX = (SPINE_HALF_WIDTH + BOARD_FORE_EDGE_X) / 2.0F;
        float shutPaperMiddleZ = BOARD_INNER_FACE_Z + BookFrames.PAPER_DEPTH / 2.0F;

        // Act
        Vector3f center = BookFrames.bookToScene(BINDING, shutAndFastened(), SCREEN_HEIGHT, UNSCALED, new Matrix4f())
                .transformPosition(shutBoardsMiddleX, BOOK_MIDDLE_Y, shutPaperMiddleZ, new Vector3f());

        // Assert: a shut book still centered on its gutter sits half its width off the screen's center
        assertEquals(0.0F, center.x, POSITION_TOLERANCE);
        assertEquals(0.0F, center.y, POSITION_TOLERANCE);
        assertEquals(0.0F, center.z, POSITION_TOLERANCE);
    }

    @Test
    void bookToScene_tipsTheTopEdgeAwayFromTheReader() {
        // Arrange: the middles of the page faces' head and tail edges
        float halfPageHeight = BookPage.HEIGHT / 2.0F;
        Matrix4f bookToScene = BookFrames.bookToScene(BINDING, new BookPose(), SCREEN_HEIGHT, UNSCALED, new Matrix4f());

        // Act
        Vector3f head = bookToScene.transformPosition(0.0F, BOOK_MIDDLE_Y + halfPageHeight, 0.0F, new Vector3f());
        Vector3f tail = bookToScene.transformPosition(0.0F, BOOK_MIDDLE_Y - halfPageHeight, 0.0F, new Vector3f());

        // Assert: a pitch of the wrong sign tips the book's top toward the reader
        assertTrue(head.z < 0.0F);
        assertTrue(tail.z > 0.0F);
    }

    @Test
    void bookToScene_tipsTheTopEdgeFartherAway_byTheExtraTilt() {
        // Arrange: the middle of the page faces' head edge
        float headY = BOOK_MIDDLE_Y + BookPage.HEIGHT / 2.0F;
        Matrix4f atRest = BookFrames.bookToScene(BINDING, new BookPose(), SCREEN_HEIGHT, UNSCALED, new Matrix4f());
        Matrix4f tilted = BookFrames.bookToScene(BINDING, new BookPose().setExtraTiltDegrees(EXTRA_TILT_DEGREES),
                SCREEN_HEIGHT, UNSCALED, new Matrix4f());

        // Act
        Vector3f headAtRest = atRest.transformPosition(0.0F, headY, 0.0F, new Vector3f());
        Vector3f tiltedHead = tilted.transformPosition(0.0F, headY, 0.0F, new Vector3f());
        Vector3f tiltedCenter = tilted.transformPosition(0.0F, BOOK_MIDDLE_Y, 0.0F, new Vector3f());

        // Assert: an extra tilt of the wrong sign tips the arriving book toward the reader, and one about another point
        // carries the book off the screen's center
        assertTrue(tiltedHead.z < headAtRest.z, "The extra tilt brings the top edge nearer the reader");
        assertEquals(0.0F, tiltedCenter.length(), POSITION_TOLERANCE);
    }

    @Test
    void bookToScene_rollsTheBookInTheScreensPlaneAboutItsCenter() {
        // Arrange: a point on the gutter's middle line, which the rest pitch leaves in the screen's plane
        double rollRadians = Math.toRadians(ROLL_DEGREES);
        Matrix4f rolled = BookFrames.bookToScene(BINDING, new BookPose().setRollDegrees(ROLL_DEGREES), SCREEN_HEIGHT,
                UNSCALED, new Matrix4f());

        // Act
        Vector3f point = rolled.transformPosition(ALONG_WIDTH, BOOK_MIDDLE_Y, 0.0F, new Vector3f());

        // Assert: a roll applied before the pitch tips the point out of the screen's plane, one of the wrong sign turns
        // it clockwise, and one about another point moves it off its circle
        assertEquals(ALONG_WIDTH * Math.cos(rollRadians), point.x, POSITION_TOLERANCE);
        assertEquals(ALONG_WIDTH * Math.sin(rollRadians), point.y, POSITION_TOLERANCE);
        assertEquals(0.0F, point.z, POSITION_TOLERANCE);
    }

    @Test
    void bookToScene_raisesTheBooksCenterStraightUp_byItsRiseInScreenHeights() {
        // Arrange
        BookPose raised = new BookPose()
                .setRise(RISE)
                .setExtraTiltDegrees(EXTRA_TILT_DEGREES)
                .setRollDegrees(ROLL_DEGREES);

        // Act
        Vector3f center = BookFrames.bookToScene(BINDING, raised, SCREEN_HEIGHT, UNSCALED, new Matrix4f())
                .transformPosition(0.0F, BOOK_MIDDLE_Y, 0.0F, new Vector3f());

        // Assert: a rise applied before the tilt and roll moves the center along the book's tipped axis, and a rise in
        // GUI px rather than screen heights barely moves it
        assertEquals(0.0F, center.x, POSITION_TOLERANCE);
        assertEquals(RISE * SCREEN_HEIGHT, center.y, POSITION_TOLERANCE);
        assertEquals(0.0F, center.z, POSITION_TOLERANCE);
    }

    @Test
    void turningSheet_liesOnEachBlocksPage_atEitherEndOfItsTravel() {
        for (int leftBlockDepth = 1; leftBlockDepth < BookFrames.PAPER_DEPTH; leftBlockDepth++) {
            // Arrange: the sheet lying exactly at each block's top, and the resting pages there
            int rightBlockDepth = BookFrames.PAPER_DEPTH - leftBlockDepth;
            BookPose open = new BookPose();
            Matrix4f onRight = BookFrames.turningSheetToBook(BINDING, open, rightBlockDepth, leftBlockDepth, 0.0F,
                    new Matrix4f());
            Matrix4f onLeft = BookFrames.turningSheetToBook(BINDING, open, rightBlockDepth, leftBlockDepth, 1.0F,
                    new Matrix4f());
            Matrix4f rectoOnRight = BookFrames.turningPageToBook(onRight, open, PageSide.RIGHT, new Matrix4f());
            Matrix4f versoOnLeft = BookFrames.turningPageToBook(onLeft, open, PageSide.LEFT, new Matrix4f());
            Matrix4f rightPage = BookFrames.restingPageToBook(BINDING, open, PageSide.RIGHT, rightBlockDepth,
                    new Matrix4f());
            Matrix4f leftPage = BookFrames.restingPageToBook(BINDING, open, PageSide.LEFT, leftBlockDepth,
                    new Matrix4f());

            for (int corner = 0; corner < 4; corner++) {
                float pageX = corner % 2 == 0 ? 0.0F : BookPage.WIDTH;
                float pageY = corner < 2 ? 0.0F : BookPage.HEIGHT;

                // Act
                Vector3f recto = rectoOnRight.transformPosition(pageX, pageY, 0.0F, new Vector3f());
                Vector3f verso = versoOnLeft.transformPosition(pageX, pageY, 0.0F, new Vector3f());

                // Assert: a hinge off the gutter's line, a sheet turned the wrong way, or a verso mirrored wrong
                // leaves the sheet off the page it lifts or the page it becomes, or reads it backward
                String message = "left block depth " + leftBlockDepth + ", corner " + corner;
                assertSamePoint(rightPage.transformPosition(pageX, pageY, 0.0F, new Vector3f()), recto, message);
                assertSamePoint(leftPage.transformPosition(pageX, pageY, 0.0F, new Vector3f()), verso, message);
            }
        }
    }

    @Test
    void turningSheet_facesEachFaceOutward_asTheRestingPageItReadsAsDoes() {
        // Arrange
        BookPose open = new BookPose();
        int depth = BookFrames.PAPER_DEPTH / 2;
        Matrix4f onRight = BookFrames.turningSheetToBook(BINDING, open, depth, depth, 0.0F, new Matrix4f());
        Matrix4f onLeft = BookFrames.turningSheetToBook(BINDING, open, depth, depth, 1.0F, new Matrix4f());

        for (PageSide side : PageSide.values()) {
            // Act
            Matrix4f face = BookFrames.turningPageToBook(side == PageSide.RIGHT ? onRight : onLeft, open, side,
                    new Matrix4f());
            Matrix4f restingPage = BookFrames.restingPageToBook(BINDING, open, side, depth, new Matrix4f());
            Vector3f faceNormal = face.transformDirection(0.0F, 0.0F, 1.0F, new Vector3f());
            Vector3f pageNormal = restingPage.transformDirection(0.0F, 0.0F, 1.0F, new Vector3f());

            // Assert: a face wound into the sheet is culled from the side it should show, and one facing the board it
            // lies on shows its back to the reader
            assertSamePoint(pageNormal, faceNormal, side + " face's normal");
            assertEquals(Math.signum(restingPage.determinant3x3()), Math.signum(face.determinant3x3()),
                    side + " face's winding");
        }
    }

    @Test
    void turningSheet_standsTowardTheReader_halfwayThroughItsTravel() {
        // Arrange: the page's fore-edge on its middle row
        BookPose open = new BookPose();
        int depth = BookFrames.PAPER_DEPTH / 2;
        Matrix4f halfway = BookFrames.turningSheetToBook(BINDING, open, depth, depth, 0.5F, new Matrix4f());
        Matrix4f restingRightPage = BookFrames.restingPageToBook(BINDING, open, PageSide.RIGHT, depth,
                new Matrix4f());

        // Act
        Vector3f standing = BookFrames.turningPageToBook(halfway, open, PageSide.RIGHT, new Matrix4f())
                .transformPosition(BookPage.WIDTH, BookPage.HEIGHT / 2.0F, 0.0F, new Vector3f());
        Vector3f lying = restingRightPage.transformPosition(BookPage.WIDTH, BookPage.HEIGHT / 2.0F, 0.0F,
                new Vector3f());

        // Assert: a sheet turned the other way swings down through the binding instead of up over the pages
        assertTrue(standing.z > lying.z + BookPage.WIDTH / 2.0F, "The sheet doesn't stand up toward the reader");
        assertEquals(0.0F, standing.x, BookPage.WIDTH / 4.0F, "The standing sheet leans off the gutter");
    }

    @Test
    void turningSheetHeight_ridesAboveItsBlock_andStacksARiffleInTheOrderItsSheetsTurn() {
        // Arrange
        int blockDepth = BookFrames.PAPER_DEPTH / 2;
        int sheetCount = BookMotionSequencer.RIFFLE_SHEETS_PAST_A_CHAPTER;

        // Act and assert: a sheet at the block's top fights its page for depth, sheets sharing a height fight each
        // other, and a stack in the wrong order shows a sheet about to turn under one that waits
        assertTrue(BookFrames.turningSheetHeight(blockDepth, 0, 1, true) > blockDepth, "A turn's sheet on the block");
        assertTrue(BookFrames.turningSheetHeight(blockDepth, 0, 1, false) > blockDepth, "A turn's sheet landed");
        for (int sheetIndex = 0; sheetIndex < sheetCount; sheetIndex++) {
            float leaving = BookFrames.turningSheetHeight(blockDepth, sheetIndex, sheetCount, true);
            float reached = BookFrames.turningSheetHeight(blockDepth, sheetIndex, sheetCount, false);
            assertTrue(leaving > blockDepth && reached > blockDepth, "Sheet " + sheetIndex + " in its block");
            if (sheetIndex > 0) {
                assertTrue(leaving < BookFrames.turningSheetHeight(blockDepth, sheetIndex - 1, sheetCount, true),
                        "Sheet " + sheetIndex + " waits above the one turning before it");
                assertTrue(reached > BookFrames.turningSheetHeight(blockDepth, sheetIndex - 1, sheetCount, false),
                        "Sheet " + sheetIndex + " lands under the one before it");
            }
        }
    }

    private static void assertSamePoint(Vector3f expected, Vector3f actual, String message) {
        assertEquals(expected.x, actual.x, POSITION_TOLERANCE, message);
        assertEquals(expected.y, actual.y, POSITION_TOLERANCE, message);
        assertEquals(expected.z, actual.z, POSITION_TOLERANCE, message);
    }

    /**
     * The shut, fastened book, centered on its shut boards.
     */
    private static BookPose shutAndFastened() {
        return new BookPose().setOpenness(0.0F).setClaspUndone(0.0F).setRecentering(0.0F);
    }

}
