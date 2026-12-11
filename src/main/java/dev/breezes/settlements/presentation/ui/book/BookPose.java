package dev.breezes.settlements.presentation.ui.book;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * Mutable pose for the villager book, initialized to its resting configuration.
 * Geometry values control how the book's parts move relative to each other. Placement values preserve the book's geometry.
 * <p>
 * Setters return this pose for chaining. Fraction setters throw IllegalArgumentException for NaN or values outside [0, 1].
 * <p>
 * Yaw values are measured in degrees about the y axis of each part's parent frame. Positive yaw rotates +x toward -z.
 */
@Getter
@Accessors(chain = true)
final class BookPose {

    /**
     * The angle in degrees that each cover turns toward the reader about its hinge in the fully open pose.
     */
    static final float OPEN_BOARD_TURN_DEGREES = 10.0F;

    /**
     * Clasp release fraction at which the clasp finishes rotating into line with the strap.
     */
    static final float CLASP_UNHOOKED_AT = 0.571F;

    /**
     * Clasp release fraction at which the strap starts swinging outward.
     */
    static final float STRAP_SWING_STARTS_AT = 0.143F;

    /**
     * Clasp release fraction from which the strap and clasp lie wholly beyond the back board's fore-edge on the shut
     * book, so the front cover can turn without the hook passing through the board. Below it, the hook reaches under
     * the back board.
     */
    static final float CLASP_HOOK_CLEAR_AT = 0.35F;

    /**
     * Yaw of a joint at its fully folded endpoint, in degrees.
     */
    private static final float SQUARE_DEGREES = 90.0F;

    /**
     * Opening fraction, from 0 with the book closed to 1 with the covers forming the resting V.
     */
    private float openness = 1.0F;

    /**
     * Clasp release fraction, from 0 with the hook fastened to the back cover to 1 with the clasp and strap fully
     * extended from the front cover.
     */
    private float claspUndone = 1.0F;

    /**
     * Ribbon extension fraction. At 0 the ribbon tips sit under the right page, inside its fore-edge. At 1 all ribbons
     * are fully extended.
     */
    private float ribbonsOut = 1.0F;

    /**
     * Backdrop opacity multiplier, from 0 for a transparent backdrop to 1 for its original opacity.
     */
    private float presence = 1.0F;

    /**
     * Vertical offset from the resting position, in screen heights. Positive values move the book up.
     */
    @Setter
    private float rise;

    /**
     * Pitch offset from the resting angle, in degrees. Positive values tilt the top edge farther away from the reader.
     */
    @Setter
    private float extraTiltDegrees;

    /**
     * Rotation in degrees about the view axis through the pose's pivot. Positive values turn the book
     * counterclockwise from the reader's perspective.
     */
    @Setter
    private float rollDegrees;

    /**
     * Interpolation fraction for the pitch and roll pivot, from 0 at the center of the closed book to 1 at the center
     * of the open gutter.
     */
    private float recentering = 1.0F;

    BookPose setOpenness(float openness) {
        this.openness = requireFraction(openness, "Openness");
        return this;
    }

    BookPose setClaspUndone(float claspUndone) {
        this.claspUndone = requireFraction(claspUndone, "Clasp undone");
        return this;
    }

    BookPose setRibbonsOut(float ribbonsOut) {
        this.ribbonsOut = requireFraction(ribbonsOut, "Ribbons out");
        return this;
    }

    BookPose setPresence(float presence) {
        this.presence = requireFraction(presence, "Presence");
        return this;
    }

    BookPose setRecentering(float recentering) {
        this.recentering = requireFraction(recentering, "Recentering");
        return this;
    }

    /**
     * Spine yaw relative to the book frame.
     */
    float spineYawDegrees() {
        return SQUARE_DEGREES * (1.0F - this.openness);
    }

    /**
     * Front cover yaw relative to the spine.
     */
    float frontCoverYawDegrees() {
        // The spine and cover turns add together so the front cover ends up parallel to the back cover when closed.
        return SQUARE_DEGREES * (1.0F - this.openness) + OPEN_BOARD_TURN_DEGREES * this.openness;
    }

    /**
     * Back cover yaw relative to the book frame.
     */
    float backCoverYawDegrees() {
        return -OPEN_BOARD_TURN_DEGREES * this.openness;
    }

    /**
     * Strap yaw relative to the front cover.
     */
    float strapYawDegrees() {
        // The clasp starts turning first, and the strap starts swinging before the clasp finishes.
        return SQUARE_DEGREES * (1.0F - progressThrough(this.claspUndone, STRAP_SWING_STARTS_AT, 1.0F));
    }

    /**
     * Clasp yaw relative to the strap.
     */
    float claspYawDegrees() {
        return SQUARE_DEGREES * (1.0F - progressThrough(this.claspUndone, 0.0F, CLASP_UNHOOKED_AT));
    }

    /**
     * Returns the fraction of the interval from start to end, clamped to [0, 1].
     */
    private static float progressThrough(float value, float start, float end) {
        return Math.clamp((value - start) / (end - start), 0.0F, 1.0F);
    }

    private static float requireFraction(float value, String valueName) {
        // Require the value to satisfy both bounds because NaN is unordered.
        if (!(value >= 0.0F && value <= 1.0F)) {
            throw new IllegalArgumentException(valueName + " must lie in 0..1, got " + value);
        }
        return value;
    }

}
