package dev.breezes.settlements.presentation.ui.book;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaperBlockTest {

    private static final float OPEN = 1.0F;
    private static final float SHUT = 0.0F;
    private static final float[] OPENNESS_SAMPLES = {SHUT, 0.25F, 0.5F, 0.75F, OPEN};
    /**
     * Deep enough to fan over several steps.
     */
    private static final int DEPTH = 9;
    private static final float POSITION_TOLERANCE = 1.0e-5F;

    @Test
    void visibleFaces_fanTheForeEdgeOutTowardTheBoard_whenOpen() {
        // Act
        List<VisibleFace> faces = visibleFaces(DEPTH, OPEN);

        // Assert: a fan reversed, or flat while open, stacks the layers wrong or hides the paper's depth
        for (int layer = 1; layer < DEPTH; layer++) {
            assertTrue(faceOf(faces, PaperBlock.Facing.FORE_EDGE, layer).minX()
                            < faceOf(faces, PaperBlock.Facing.FORE_EDGE, layer - 1).minX(),
                    "Layer " + layer + " reaches as far as the layer beneath it");
        }
    }

    @Test
    void visibleFaces_keepTheForeEdgeFlushAndShowNoSteps_whenShut() {
        // Act
        List<VisibleFace> faces = visibleFaces(DEPTH, SHUT);

        // Assert: a fan left out while shut pokes the lower layers past the rest
        float flushX = facesFacing(faces, PaperBlock.Facing.FORE_EDGE).getFirst().minX();
        for (VisibleFace foreEdge : facesFacing(faces, PaperBlock.Facing.FORE_EDGE)) {
            assertEquals(flushX, foreEdge.minX(), POSITION_TOLERANCE, "Layer " + foreEdge.layer());
        }
        assertTrue(facesFacing(faces, PaperBlock.Facing.TOP).isEmpty(), "A flush fore-edge has no steps to show");
    }

    @Test
    void visibleFaces_keepTheHeadTailAndGutterFlush_atEveryOpenness() {
        for (float openness : OPENNESS_SAMPLES) {
            // Arrange
            float gutterEnd = PaperBlock.gutterEnd(openness);

            // Act
            List<VisibleFace> faces = visibleFaces(DEPTH, openness);

            // Assert: a layer inset at the head, tail, or gutter breaks the trimmed edges a bound book keeps
            float headY = facesFacing(faces, PaperBlock.Facing.HEAD).getFirst().minY();
            float tailY = facesFacing(faces, PaperBlock.Facing.TAIL).getFirst().minY();
            for (VisibleFace face : faces) {
                String message = face.facing() + " face of layer " + face.layer() + " at openness " + openness;
                assertTrue(face.minY() >= tailY && face.maxY() <= headY, message + " passes the head or tail");
                if (face.facing() == PaperBlock.Facing.HEAD || face.facing() == PaperBlock.Facing.TAIL) {
                    assertEquals(gutterEnd, face.minX(), POSITION_TOLERANCE, message);
                    assertEquals(face.facing() == PaperBlock.Facing.HEAD ? headY : tailY, face.minY(),
                            POSITION_TOLERANCE, message);
                }
            }
        }
    }

    @Test
    void visibleFaces_letTheTopLayerSpanExactlyOnePage_atEveryOpenness() {
        for (float openness : OPENNESS_SAMPLES) {
            // Act
            VisibleFace topLayerHead = faceOf(visibleFaces(DEPTH, openness), PaperBlock.Facing.HEAD, DEPTH - 1);

            // Assert: a top layer longer or shorter than the page it carries shows paper past the page's edge, or the
            // page overhangs it
            assertEquals(BookPage.WIDTH, topLayerHead.maxX() - topLayerHead.minX(), POSITION_TOLERANCE,
                    "At openness " + openness);
        }
    }

    @Test
    void visibleFaces_leaveTheTopLayersTopToThePage() {
        for (float openness : OPENNESS_SAMPLES) {
            // Act
            List<VisibleFace> tops = facesFacing(visibleFaces(DEPTH, openness), PaperBlock.Facing.TOP);

            // Assert: a face drawn in the page's own plane fights the page for depth
            for (VisibleFace top : tops) {
                assertTrue(top.maxZ() < DEPTH, "Layer " + top.layer() + " has a top in the page's plane");
            }
        }
    }

    @Test
    void visibleFaces_showEachStepWhereALayerReachesPastTheOneAbove_whenOpen() {
        // Act
        List<VisibleFace> faces = visibleFaces(DEPTH, OPEN);

        // Assert: a step missing leaves a gap in the fan, and one too wide overlaps the layer above
        for (int layer = 0; layer < DEPTH - 1; layer++) {
            VisibleFace top = faceOf(faces, PaperBlock.Facing.TOP, layer);
            String message = "Layer " + layer;
            assertEquals(faceOf(faces, PaperBlock.Facing.FORE_EDGE, layer + 1).minX(), top.minX(), POSITION_TOLERANCE,
                    message);
            assertEquals(faceOf(faces, PaperBlock.Facing.FORE_EDGE, layer).minX(), top.maxX(), POSITION_TOLERANCE,
                    message);
            assertEquals(layer + 1.0F, top.minZ(), POSITION_TOLERANCE, message);
        }
    }

    @Test
    void visibleFaces_stackOneLayerPerPixelOfDepth() {
        // Act
        List<VisibleFace> foreEdges = facesFacing(visibleFaces(DEPTH, OPEN), PaperBlock.Facing.FORE_EDGE);

        // Assert: a layer too many or too few makes the shut book thicker or thinner than its boards allow
        assertEquals(DEPTH, foreEdges.size());
        for (int layer = 0; layer < DEPTH; layer++) {
            VisibleFace foreEdge = faceOf(foreEdges, PaperBlock.Facing.FORE_EDGE, layer);
            assertEquals(layer, foreEdge.minZ(), POSITION_TOLERANCE);
            assertEquals(layer + 1.0F, foreEdge.maxZ(), POSITION_TOLERANCE);
        }
    }

    @Test
    void visibleFaces_rejectABlockWithNoLayerOrAnOpennessOutsideZeroToOne() {
        // Act and assert: a block with no layer leaves a hole between the boards, and an openness past 1 fans the
        // paper past its boards
        assertThrows(IllegalArgumentException.class, () -> visibleFaces(0, OPEN));
        assertThrows(IllegalArgumentException.class, () -> visibleFaces(DEPTH, OPEN + 1.0F));
    }

    @Test
    void gutterEnd_slidesBackFromTheGutter_asTheBookShuts() {
        // Act and assert: a slide that grows as the book opens drags open pages off their hinge, and one that never
        // slides leaves the shut paper inside the spine
        for (int sample = 1; sample < OPENNESS_SAMPLES.length; sample++) {
            assertTrue(PaperBlock.gutterEnd(OPENNESS_SAMPLES[sample - 1]) > PaperBlock.gutterEnd(OPENNESS_SAMPLES[sample]),
                    "At openness " + OPENNESS_SAMPLES[sample]);
        }
    }

    /**
     * Every face the block shows, in the order the block visits them.
     */
    private static List<VisibleFace> visibleFaces(int depth, float openness) {
        List<VisibleFace> faces = new ArrayList<>();
        PaperBlock.visitVisibleFaces(depth, openness, (layer, facing, minX, maxX, minY, maxY, minZ, maxZ) ->
                faces.add(new VisibleFace(layer, facing, minX, maxX, minY, maxY, minZ, maxZ)));
        return faces;
    }

    private static List<VisibleFace> facesFacing(List<VisibleFace> faces, PaperBlock.Facing facing) {
        return faces.stream().filter(face -> face.facing() == facing).toList();
    }

    /**
     * The layer's one face of the facing.
     */
    private static VisibleFace faceOf(List<VisibleFace> faces, PaperBlock.Facing facing, int layer) {
        List<VisibleFace> matching = faces.stream()
                .filter(face -> face.facing() == facing && face.layer() == layer)
                .toList();
        assertEquals(1, matching.size(), "Layer " + layer + "'s " + facing + " faces");
        return matching.getFirst();
    }

    /**
     * One face as the block visits it.
     */
    private record VisibleFace(int layer,
                               PaperBlock.Facing facing,
                               float minX,
                               float maxX,
                               float minY,
                               float maxY,
                               float minZ,
                               float maxZ) {
    }

}
