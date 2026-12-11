package dev.breezes.settlements.presentation.ui.book;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import javax.annotation.Nonnull;

/**
 * One block of paper between the boards, built from 1 px layers counted up from its board, with its page lying on the
 * top layer. Open, each layer below the top reaches farther toward the fore-edge, so the fore-edge fans out toward
 * the board; shut, it is flush. Every layer shares the block's gutter end, head, and tail.
 * <p>
 * The block's frame measures x from the gutter toward the block's fore-edge, y up from the book's vertical middle, and
 * z up from its board's inner face, in GUI px.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PaperBlock {

    /**
     * How far an open block's gutter end lies from the gutter, in GUI px.
     */
    private static final float OPEN_GUTTER_END = 2.0F;

    /**
     * How far both blocks slide back from the gutter as the book shuts, in GUI px.
     */
    private static final float CLOSING_SLIDE = 4.0F;

    /**
     * How much farther each layer reaches than the layer above it while the book lies open, in GUI px.
     */
    private static final float FAN_STEP = 0.75F;

    private static final float HEAD_Y = BookPage.HEIGHT / 2.0F;
    private static final float TAIL_Y = -BookPage.HEIGHT / 2.0F;

    /**
     * Where the block's gutter end lies at the openness, in GUI px from the gutter.
     */
    static float gutterEnd(float openness) {
        return OPEN_GUTTER_END + CLOSING_SLIDE * (1.0F - openness);
    }

    /**
     * Visits every face of the block that can be seen from outside it: each layer's fore-edge, head, and tail, and the
     * strip of its top that reaches past the layer above. The top layer's top is left out, since the page covers it, as
     * are the gutter ends and the bottom, which the binding hides. It allocates nothing, so a motion can rebuild the
     * block every frame.
     *
     * @param depth    how many layers the block holds, its thickness in GUI px
     * @param openness from 0, shut, to 1, open
     * @throws IllegalArgumentException if the depth is not positive or the openness lies outside 0 to 1
     */
    static void visitVisibleFaces(int depth, float openness, @Nonnull FaceVisitor visitor) {
        // Plain branches, since Validate would allocate its arguments on every frame of a motion
        if (depth <= 0) {
            throw new IllegalArgumentException("A paper block needs at least one layer, got " + depth);
        }
        if (!(openness >= 0.0F && openness <= 1.0F)) {
            throw new IllegalArgumentException("Openness must lie in 0..1, got " + openness);
        }

        float gutterEnd = gutterEnd(openness);
        for (int layer = 0; layer < depth; layer++) {
            float foreEnd = foreEnd(layer, depth, gutterEnd, openness);
            float bottom = layer;
            float top = layer + 1.0F;
            visitor.visitFace(layer, Facing.FORE_EDGE, foreEnd, foreEnd, TAIL_Y, HEAD_Y, bottom, top);
            visitor.visitFace(layer, Facing.HEAD, gutterEnd, foreEnd, HEAD_Y, HEAD_Y, bottom, top);
            visitor.visitFace(layer, Facing.TAIL, gutterEnd, foreEnd, TAIL_Y, TAIL_Y, bottom, top);

            boolean underAnotherLayer = layer < depth - 1;
            float foreEndAbove = foreEnd(layer + 1, depth, gutterEnd, openness);
            if (underAnotherLayer && foreEnd > foreEndAbove) {
                visitor.visitFace(layer, Facing.TOP, foreEndAbove, foreEnd, TAIL_Y, HEAD_Y, top, top);
            }
        }
    }

    /**
     * The extra reach in GUI pixels of the given layer's fore-edge beyond the top layer's fore-edge.
     *
     * @param height   the layer's top, in GUI px above the board, from 1 for the bottom layer to the depth for the top
     * @param depth    how many layers the block holds
     * @param openness from 0, shut, to 1, open
     */
    private static float fanReachAtHeight(int height, int depth, float openness) {
        return FAN_STEP * openness * (depth - height);
    }

    private static float foreEnd(int layer, int depth, float gutterEnd, float openness) {
        return gutterEnd + BookPage.WIDTH + fanReachAtHeight(layer + 1, depth, openness);
    }

    /**
     * Takes each visible face of a block in turn.
     */
    @FunctionalInterface
    interface FaceVisitor {

        /**
         * Takes one face of a layer: an axis-aligned rectangle in the block's frame, flat along its facing's axis, so
         * the bounds on that axis are equal.
         *
         * @param layer which layer the face belongs to, counted up from the board
         */
        void visitFace(int layer,
                       @Nonnull Facing facing,
                       float minX,
                       float maxX,
                       float minY,
                       float maxY,
                       float minZ,
                       float maxZ);

    }

    /**
     * Which way a face looks out of its block.
     */
    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    enum Facing {

        FORE_EDGE(new Vector3f(1.0F, 0.0F, 0.0F)),
        HEAD(new Vector3f(0.0F, 1.0F, 0.0F)),
        TAIL(new Vector3f(0.0F, -1.0F, 0.0F)),
        TOP(new Vector3f(0.0F, 0.0F, 1.0F));

        /**
         * The face's outward normal in the block's frame.
         */
        private final Vector3fc outwardNormal;

    }

}
