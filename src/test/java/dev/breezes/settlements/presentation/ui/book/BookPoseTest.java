package dev.breezes.settlements.presentation.ui.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookPoseTest {

    private static final float ANGLE_TOLERANCE = 1.0e-4F;
    private static final float SQUARE_DEGREES = 90.0F;
    private static final float HALF_TURN_DEGREES = 180.0F;

    @Test
    void coverYaws_laySpineFlatAndTurnTheBoardsIntoAMirroredV_whenOpen() {
        // Act
        BookPose open = new BookPose().setOpenness(1.0F).setClaspUndone(1.0F);

        // Assert: a spine left turned, or boards turned unequally or the same way, opens the book lopsided or flat
        assertEquals(0.0F, open.spineYawDegrees(), ANGLE_TOLERANCE);
        assertEquals(-open.backCoverYawDegrees(), open.frontCoverYawDegrees(), ANGLE_TOLERANCE);
        assertTrue(open.backCoverYawDegrees() != 0.0F, "The open book lies flat, with no V");
    }

    @Test
    void coverYaws_turnTheFrontCoverOverOntoTheBackCover_whenShut() {
        // Act
        BookPose shut = new BookPose().setOpenness(0.0F).setClaspUndone(1.0F);

        // Assert: a front cover turned relative to the wrong parent, or a back cover still turned, shuts the boards
        // out of parallel
        assertEquals(HALF_TURN_DEGREES, shut.spineYawDegrees() + shut.frontCoverYawDegrees(), ANGLE_TOLERANCE);
        assertEquals(0.0F, shut.backCoverYawDegrees(), ANGLE_TOLERANCE);
    }

    @Test
    void strapAndClasp_wrapTheForeEdgeOntoTheBackBoard_whenFastened() {
        // Act
        BookPose fastened = new BookPose().setOpenness(0.0F).setClaspUndone(0.0F);

        // Assert: a strap not square to the cover misses the fore-edge, and a clasp not square to the strap misses the
        // back board
        assertEquals(SQUARE_DEGREES, fastened.strapYawDegrees(), ANGLE_TOLERANCE);
        assertEquals(SQUARE_DEGREES, fastened.claspYawDegrees(), ANGLE_TOLERANCE);
    }

    @Test
    void strapAndClasp_lieStraightOut_whenUndone() {
        // Act
        BookPose undone = new BookPose().setOpenness(1.0F).setClaspUndone(1.0F);

        // Assert: a strap or clasp left turned sticks out of the open book's line
        assertEquals(0.0F, undone.strapYawDegrees(), ANGLE_TOLERANCE);
        assertEquals(0.0F, undone.claspYawDegrees(), ANGLE_TOLERANCE);
    }

    @Test
    void clasp_leavesTheBackBoardBeforeTheStrapSwings() {
        // Arrange: where the strap starts to swing, and where the hook is clear of the back board
        BookPose strapStarting = new BookPose().setOpenness(0.0F).setClaspUndone(BookPose.STRAP_SWING_STARTS_AT);
        BookPose claspUnhooked = new BookPose().setOpenness(0.0F).setClaspUndone(BookPose.CLASP_UNHOOKED_AT);

        // Act and assert: a strap swinging first drags the hook through the back board
        assertEquals(SQUARE_DEGREES, strapStarting.strapYawDegrees(), ANGLE_TOLERANCE);
        assertTrue(strapStarting.claspYawDegrees() < SQUARE_DEGREES, "The clasp waits for the strap");
        assertEquals(0.0F, claspUnhooked.claspYawDegrees(), ANGLE_TOLERANCE);
        assertTrue(claspUnhooked.strapYawDegrees() > 0.0F, "The strap is already straight out");
    }

    @Test
    void newPose_standsAtRest() {
        // Act
        BookPose pose = new BookPose();

        // Assert: a pose that starts anywhere else draws a book that has not finished arriving
        assertEquals(1.0F, pose.getOpenness());
        assertEquals(1.0F, pose.getClaspUndone());
        assertEquals(1.0F, pose.getRibbonsOut());
        assertEquals(1.0F, pose.getPresence());
        assertEquals(0.0F, pose.getRise());
        assertEquals(0.0F, pose.getExtraTiltDegrees());
        assertEquals(0.0F, pose.getRollDegrees());
        assertEquals(1.0F, pose.getRecentering());
    }

    @Test
    void rejectsAFractionalValueOutsideZeroToOne() {
        // Arrange
        BookPose pose = new BookPose();

        // Act and assert
        // Excess openness would turn the boards past the resting V
        assertThrows(IllegalArgumentException.class, () -> pose.setOpenness(1.5F));
        // Negative clasp travel would turn the hook into the board
        assertThrows(IllegalArgumentException.class, () -> pose.setClaspUndone(-0.5F));
        // Negative ribbon travel would pull the tips past the retraction inset
        assertThrows(IllegalArgumentException.class, () -> pose.setRibbonsOut(-0.5F));
        // Excess presence would darken the backdrop more than a vanilla screen
        assertThrows(IllegalArgumentException.class, () -> pose.setPresence(1.5F));
        // Negative recentering would shift the pivot past the midpoint of the shut boards
        assertThrows(IllegalArgumentException.class, () -> pose.setRecentering(-0.5F));
        assertThrows(IllegalArgumentException.class, () -> pose.setOpenness(Float.NaN));
    }

}
