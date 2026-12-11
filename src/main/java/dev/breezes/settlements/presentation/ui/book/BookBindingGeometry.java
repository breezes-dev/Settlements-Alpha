package dev.breezes.settlements.presentation.ui.book;

import lombok.Builder;
import org.apache.commons.lang3.Validate;
import org.joml.Vector3fc;

/**
 * The binding's geometry in the book's frame with every bone unturned, as the open, flat book. The cover pivots lie on
 * the boards' inner faces, along each board's spine edge.
 *
 * @param bookPivot            the book bone's pivot, the middle of the gutter at the paper's mid-depth
 * @param backCoverPivot       where the back cover turns
 * @param spinePivot           where the spine turns, carrying the front cover
 * @param frontCoverPivot      where the front cover turns on the spine
 * @param backBoardForeEdgeX   the x of the back board's edge away from the spine
 * @param boardHeadEdgeY       the y of the boards' top edge
 * @param spineTailEdgeY       the y of the spine's bottom edge
 * @param spineOuterFaceZ      the z of the spine face with an outward normal pointing along negative z
 * @param frontBoardOuterFaceZ the z of the front board's outer face
 * @param openStrapRootX       the x where the open strap meets the front board's fore-edge
 * @param openClaspTipX        the x of the open clasp's tip, farther from the spine than the strap's root
 * @param openClaspCenterY     the y of the open strap and clasp's middle line
 * @param openClaspHalfHeight  how far the clasp plate reaches either side of that line
 * @param openStrapZ           the z of the open strap's middle
 */
@Builder
record BookBindingGeometry(Vector3fc bookPivot,
                           Vector3fc backCoverPivot,
                           Vector3fc spinePivot,
                           Vector3fc frontCoverPivot,
                           float backBoardForeEdgeX,
                           float boardHeadEdgeY,
                           float spineTailEdgeY,
                           float spineOuterFaceZ,
                           float frontBoardOuterFaceZ,
                           float openStrapRootX,
                           float openClaspTipX,
                           float openClaspCenterY,
                           float openClaspHalfHeight,
                           float openStrapZ) {

    BookBindingGeometry {
        Validate.notNull(bookPivot, "The binding needs the book bone's pivot");
        Validate.notNull(backCoverPivot, "The binding needs the back cover's pivot");
        Validate.notNull(spinePivot, "The binding needs the spine's pivot");
        Validate.notNull(frontCoverPivot, "The binding needs the front cover's pivot");
    }

}
