package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;

import javax.annotation.Nonnull;

/**
 * Coordinate transforms for a posed book.
 * <p>
 * The book frame matches the flat, unposed binding in Blockbench, with the gutter at x = 0.
 * The book and scene frames use GUI pixels, with x to the right, y up, and z toward the reader.
 * <p>
 * Surface-local coordinates also use GUI pixels, with x to the right, y down, and z out of the face. The origin is the
 * top-left corner in the surface's reading orientation.
 * <p>
 * Each transform overwrites and returns the supplied destination matrix.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BookFrames {

    /**
     * The combined thickness of the left and right paper blocks, in GUI pixels.
     */
    static final int PAPER_DEPTH = 12;

    /**
     * The book's pitch at rest, in degrees; negative tips its top edge away from the reader.
     */
    private static final float REST_PITCH_DEGREES = -16.0F;

    // The plate center is measured in the flat book frame.
    private static final float COVER_PLATE_CENTER_X = -90.0F;
    private static final float COVER_PLATE_CENTER_Y = 160.5F;
    /**
     * Clearance between the plate and the outside of the front board, in GUI pixels.
     */
    private static final float COVER_PLATE_PROUD = 0.3F;

    /**
     * How far a page turn's single sheet rides above the blocks, in GUI pixels.
     */
    private static final float SINGLE_SHEET_RIDE = 0.3F;

    /**
     * How far a riffle's stack of sheets starts above its block, in GUI pixels.
     */
    private static final float RIFFLE_STACK_BASE = 0.2F;

    /**
     * How far apart a riffle's stacked sheets lie, in GUI pixels: far under a pixel on screen, yet wide enough for the
     * depth buffer to tell them apart under the book's clip planes.
     */
    private static final float RIFFLE_STACK_STEP = 0.12F;

    private static final float HALF_TURN_DEGREES = 180.0F;

    /**
     * Maps book coordinates to scene coordinates. Pitch, roll, and uniform scaling act about the center selected by
     * the pose. That center maps to the scene origin plus the vertical rise, which grows in proportion to scales
     * above 1 and stays the same at smaller scales. Scaling preserves the directions and angles set by the rotations.
     *
     * @param screenHeight the screen height in GUI pixels, used to convert rise from screen heights to pixels
     * @param bookScale    the positive, finite multiplier on the book's size
     */
    static Matrix4f bookToScene(@Nonnull BookBindingGeometry binding,
                                @Nonnull BookPose pose,
                                float screenHeight,
                                float bookScale,
                                @Nonnull Matrix4f destination) {
        Vector3fc openCenter = binding.bookPivot();
        float shutCenterX = (binding.backCoverPivot().x() + binding.backBoardForeEdgeX()) / 2.0F;
        // The closed book's depth midpoint lies halfway through the paper, measured from the back board's inner face
        float shutCenterZ = binding.backCoverPivot().z() + PAPER_DEPTH / 2.0F;
        // The rotation center shifts between the closed boards' midpoint and the open gutter pivot
        float recentering = pose.getRecentering();
        float centerX = shutCenterX + (openCenter.x() - shutCenterX) * recentering;
        float centerZ = shutCenterZ + (openCenter.z() - shutCenterZ) * recentering;
        // Positive extra tilt tips the top edge farther away, which requires a more negative x rotation.
        float pitchDegrees = REST_PITCH_DEGREES - pose.getExtraTiltDegrees();

        // Increase travel so larger books still start out of sight, and keep the full travel for smaller books
        float riseScale = Math.max(1.0F, bookScale);
        // Recenter before scaling and rotating to keep the pivot fixed, with roll and rise on scene axes
        return destination.translation(0.0F, pose.getRise() * screenHeight * riseScale, 0.0F)
                .rotateZ((float) Math.toRadians(pose.getRollDegrees()))
                .rotateX((float) Math.toRadians(pitchDegrees))
                .scale(bookScale)
                .translate(-centerX, -openCenter.y(), -centerZ);
    }

    /**
     * Maps points on the flat, unposed cover to their positions in the posed book frame. LEFT selects the front
     * cover, and RIGHT selects the back cover.
     */
    static Matrix4f coverToBook(@Nonnull BookBindingGeometry binding,
                                @Nonnull BookPose pose,
                                @Nonnull PageSide side,
                                @Nonnull Matrix4f destination) {
        destination.identity();
        if (side == PageSide.RIGHT) {
            return turnAbout(destination, binding.backCoverPivot(), pose.backCoverYawDegrees());
        }

        // Compose the front cover's yaw in the spine frame so the front hinge follows the spine
        turnAbout(destination, binding.spinePivot(), pose.spineYawDegrees());
        return turnAbout(destination, binding.frontCoverPivot(), pose.frontCoverYawDegrees());
    }

    /**
     * Maps {@link PaperBlock} coordinates on the given side to the posed book frame. The left-side transform reverses
     * face winding.
     */
    static Matrix4f blockToBook(@Nonnull BookBindingGeometry binding,
                                @Nonnull BookPose pose,
                                @Nonnull PageSide side,
                                @Nonnull Matrix4f destination) {
        coverToBook(binding, pose, side, destination);
        // A paper block's base sits on the board's inner face, where the hinge lies
        Vector3fc coverPivot = side == PageSide.RIGHT ? binding.backCoverPivot() : binding.frontCoverPivot();
        destination.translate(binding.bookPivot().x(), binding.bookPivot().y(), coverPivot.z());
        if (side == PageSide.LEFT) {
            // Both blocks measure x toward their fore-edge, so the left block needs a reflection
            destination.scale(-1.0F, 1.0F, 1.0F);
        }
        return destination;
    }

    /**
     * Maps page-local coordinates to the posed book frame. The page covers the block's top layer from its gutter edge.
     *
     * @param blockDepth the thickness of the block on the given side, in GUI pixels
     */
    static Matrix4f restingPageToBook(@Nonnull BookBindingGeometry binding,
                                      @Nonnull BookPose pose,
                                      @Nonnull PageSide side,
                                      int blockDepth,
                                      @Nonnull Matrix4f destination) {
        return surfaceOnBlockToBook(binding, pose, side, PaperBlock.gutterEnd(pose.getOpenness()), BookPage.WIDTH,
                BookPage.HEIGHT / 2.0F, blockDepth, destination);
    }

    /**
     * Maps local coordinates on a paper block surface to the posed book frame. The top-left corner is defined from the
     * reader's view of the open book.
     */
    static Matrix4f blockSurfaceToBook(@Nonnull BookBindingGeometry binding,
                                       @Nonnull BookPose pose,
                                       @Nonnull PaperBlockSurface surface,
                                       @Nonnull Matrix4f destination) {
        return surfaceOnBlockToBook(binding, pose, surface.getSide(), surface.getGutterSideX(), surface.getWidth(),
                surface.getTopY(), surface.getZ(), destination);
    }

    /**
     * Maps local coordinates on the plate outside the front cover to the posed book frame. The top-left corner is
     * defined from the reader's view of the shut book.
     */
    static Matrix4f coverPlateToBook(@Nonnull BookBindingGeometry binding,
                                     @Nonnull BookPose pose,
                                     @Nonnull Matrix4f destination) {
        coverToBook(binding, pose, PageSide.LEFT, destination);
        // The flat front cover faces out along -z. Closing it reverses x, so the plate starts with x mirrored to read
        // left to right when shut
        return destination.translate(COVER_PLATE_CENTER_X + CoverPlate.WIDTH / 2.0F,
                        COVER_PLATE_CENTER_Y + CoverPlate.HEIGHT / 2.0F,
                        binding.frontBoardOuterFaceZ() - COVER_PLATE_PROUD)
                .scale(-1.0F, -1.0F, -1.0F);
    }

    /**
     * Returns how far above its board a turning sheet lies on a block, before it leaves or once it has landed, in GUI
     * pixels. A page turn's sheet rides just above the block. A riffle stacks its sheets above it: on the block they
     * leave, the first sheet to turn lies on top, and on the block they reach, the last to land does.
     *
     * @param blockDepth the block's depth in whole layers
     * @param sheetIndex the sheet's place in start order
     * @param sheetCount how many sheets turn
     * @param leaving    whether the sheets leave this block rather than reach it
     */
    static float turningSheetHeight(int blockDepth, int sheetIndex, int sheetCount, boolean leaving) {
        if (sheetCount == 1) {
            return blockDepth + SINGLE_SHEET_RIDE;
        }
        int placeInStack = leaving ? sheetCount - sheetIndex : sheetIndex + 1;
        return blockDepth + RIFFLE_STACK_BASE + RIFFLE_STACK_STEP * placeInStack;
    }

    /**
     * Maps a turning sheet's frame to the posed book frame. The frame measures x from the sheet's hinge toward its
     * fore-edge, y up from the book's vertical middle, and z out of its recto.
     * <p>
     * At travel 0 the sheet lies recto up on the right block, at the height above its board, and at 1 recto down on
     * the left block. Between them, its hinge moves along the gutter's line from one block's top to the other's, while
     * the sheet turns toward the reader from one block's plane to the other's.
     *
     * @param rightHeight the sheet's height above the back board where it lies on the right block
     * @param leftHeight  the sheet's height above the front board where it lies on the left block
     * @param travel      from 0 on the right block to 1 on the left
     */
    static Matrix4f turningSheetToBook(@Nonnull BookBindingGeometry binding,
                                       @Nonnull BookPose pose,
                                       float rightHeight,
                                       float leftHeight,
                                       float travel,
                                       @Nonnull Matrix4f destination) {
        // A block's gutter's line is its frame's x 0; each hinge is where that line crosses the block's top at the
        // book's middle, read off the block's frame column by column so no vector is needed
        blockToBook(binding, pose, PageSide.RIGHT, destination);
        float rightHingeX = destination.m20() * rightHeight + destination.m30();
        float rightHingeY = destination.m21() * rightHeight + destination.m31();
        float rightHingeZ = destination.m22() * rightHeight + destination.m32();
        blockToBook(binding, pose, PageSide.LEFT, destination);
        float leftHingeX = destination.m20() * leftHeight + destination.m30();
        float leftHingeY = destination.m21() * leftHeight + destination.m31();
        float leftHingeZ = destination.m22() * leftHeight + destination.m32();

        // Each block's plane as the yaw of the direction from its gutter to its fore-edge. The left block's x runs
        // opposite its cover's, and taking that yaw a half turn back lifts the sheet toward the reader, not into the
        // binding
        float rightYawDegrees = pose.backCoverYawDegrees();
        float leftYawDegrees = pose.spineYawDegrees() + pose.frontCoverYawDegrees() - HALF_TURN_DEGREES;
        float yawDegrees = rightYawDegrees + (leftYawDegrees - rightYawDegrees) * travel;
        return destination.translation(rightHingeX + (leftHingeX - rightHingeX) * travel,
                        rightHingeY + (leftHingeY - rightHingeY) * travel,
                        rightHingeZ + (leftHingeZ - rightHingeZ) * travel)
                .rotateY((float) Math.toRadians(yawDegrees));
    }

    /**
     * Maps page-local coordinates on one face of a turning sheet to the posed book frame, the page lying where it
     * lies on its resting block.
     *
     * @param sheetToBook the sheet's frame, as turningSheetToBook gives it
     * @param side        RIGHT for the recto, which reads as a right page, and LEFT for the verso, which reads as a
     *                    left page
     */
    static Matrix4f turningPageToBook(@Nonnull Matrix4fc sheetToBook,
                                      @Nonnull BookPose pose,
                                      @Nonnull PageSide side,
                                      @Nonnull Matrix4f destination) {
        return sheetSurfaceToBook(sheetToBook, side, PaperBlock.gutterEnd(pose.getOpenness()), BookPage.WIDTH,
                BookPage.HEIGHT / 2.0F, 0.0F, destination);
    }

    /**
     * Maps local coordinates on a surface lying on one face of a turning sheet to the posed book frame. The top-left
     * corner is defined as for a surface on the block where that face lies up: the recto as on the right block, and
     * the verso as on the left.
     *
     * @param sheetToBook the sheet's frame, as turningSheetToBook gives it
     * @param side        RIGHT for the recto and LEFT for the verso
     * @param gutterSideX where the surface's edge nearer the hinge lies, in the sheet's frame
     * @param width       the surface's width, in GUI pixels
     * @param topY        where the surface's edge nearer the head lies, in the sheet's frame
     * @param offFace     how far the surface stands out from the face, in GUI pixels
     */
    static Matrix4f sheetSurfaceToBook(@Nonnull Matrix4fc sheetToBook,
                                       @Nonnull PageSide side,
                                       float gutterSideX,
                                       int width,
                                       float topY,
                                       float offFace,
                                       @Nonnull Matrix4f destination) {
        destination.set(sheetToBook);
        // Both faces flip y because the sheet's frame, like a block's, measures y toward the head
        if (side == PageSide.RIGHT) {
            return destination.translate(gutterSideX, topY, offFace).scale(1.0F, -1.0F, 1.0F);
        }
        // The verso faces out of the sheet's back and reads with x reversed. Flipping z with x keeps its winding
        // facing outward, as a left page's does
        return destination.translate(gutterSideX + width, topY, -offFace).scale(-1.0F, -1.0F, -1.0F);
    }

    private static Matrix4f surfaceOnBlockToBook(@Nonnull BookBindingGeometry binding,
                                                 @Nonnull BookPose pose,
                                                 @Nonnull PageSide side,
                                                 float gutterSideX,
                                                 int width,
                                                 float topY,
                                                 float z,
                                                 @Nonnull Matrix4f destination) {
        blockToBook(binding, pose, side, destination);
        // Both sides flip y because block coordinates increase toward the head
        if (side == PageSide.RIGHT) {
            return destination.translate(gutterSideX, topY, z).scale(1.0F, -1.0F, 1.0F);
        }
        // The left surface starts at its edge farthest from the gutter. Offset by its width and reverse x so local x
        // increases toward the gutter
        return destination.translate(gutterSideX + width, topY, z).scale(-1.0F, -1.0F, 1.0F);
    }

    private static Matrix4f turnAbout(@Nonnull Matrix4f matrix, @Nonnull Vector3fc pivot, float yawDegrees) {
        return matrix.translate(pivot)
                .rotateY((float) Math.toRadians(yawDegrees))
                .translate(-pivot.x(), -pivot.y(), -pivot.z());
    }

}
