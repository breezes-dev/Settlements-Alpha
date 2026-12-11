package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.book.BookPickTarget.Kind;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookPickTargetsTest {

    private static final float PAGE_WIDTH = 162.0F;
    private static final float PAGE_HEIGHT = 200.0F;
    private static final float RIBBON_WIDTH = 60.0F;
    private static final float RIBBON_HEIGHT = 12.0F;
    private static final double LOCAL_TOLERANCE = 1.0e-3;

    /**
     * A perspective camera looking at the scene's plane z 0, the scene's origin at the screen's center.
     */
    private static Matrix4f sceneToClip() {
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(30.0), 16.0F / 9.0F, 300.0F, 1000.0F);
        return projection.translate(0.0F, 0.0F, -640.0F);
    }

    /**
     * The scene frame of a rectangle whose corner lies at the given scene point, at the given height off the plane.
     */
    private static Matrix4f rectangleAt(float sceneX, float sceneY, float height) {
        return new Matrix4f().translation(sceneX, sceneY, height);
    }

    /**
     * Where a scene point lands on screen under the camera.
     */
    private static float[] ndcOf(float sceneX, float sceneY) {
        Vector4f clip = sceneToClip().transform(new Vector4f(sceneX, sceneY, 0.0F, 1.0F));
        return new float[]{clip.x / clip.w, clip.y / clip.w};
    }

    @Test
    void pickNearest_choosesThePage_whenARibbonLiesUnderItUnderTheCursor() {
        // Arrange: the ribbon, listed first, lies a hair under the page, and the cursor is over both
        BookPickTargets targets = new BookPickTargets(4);
        targets.add(Kind.RIBBON, 1, true, rectangleAt(0.0F, 0.0F, -0.06F), RIBBON_WIDTH, RIBBON_HEIGHT);
        targets.add(Kind.PAGE, 0, false, rectangleAt(0.0F, 0.0F, 0.0F), PAGE_WIDTH, PAGE_HEIGHT);
        float[] cursor = ndcOf(10.5F, 5.5F);

        // Act
        BookPickTarget picked = targets.pickNearest(sceneToClip(), cursor[0], cursor[1]);

        // Assert: taking the first hit in list order would let a click through the page onto the ribbon beneath
        assertNotNull(picked);
        assertEquals(Kind.PAGE, picked.getKind());
    }

    @Test
    void pickNearest_choosesThePage_whenItIsListedBeforeARibbonUnderIt() {
        // Arrange: the page, listed first, lies a hair over the ribbon, and the cursor is over both
        BookPickTargets targets = new BookPickTargets(4);
        targets.add(Kind.PAGE, 0, false, rectangleAt(0.0F, 0.0F, 0.0F), PAGE_WIDTH, PAGE_HEIGHT);
        targets.add(Kind.RIBBON, 1, true, rectangleAt(0.0F, 0.0F, -0.06F), RIBBON_WIDTH, RIBBON_HEIGHT);
        float[] cursor = ndcOf(10.5F, 5.5F);

        // Act
        BookPickTarget picked = targets.pickNearest(sceneToClip(), cursor[0], cursor[1]);

        // Assert: taking the last hit in list order would let a click through the page onto the ribbon beneath
        assertNotNull(picked);
        assertEquals(Kind.PAGE, picked.getKind());
    }

    @Test
    void pickNearest_choosesTheRibbon_whereItReachesPastThePage() {
        // Arrange: the ribbon's tail runs beyond the page's right edge
        BookPickTargets targets = new BookPickTargets(4);
        targets.add(Kind.PAGE, 0, false, rectangleAt(0.0F, 0.0F, 0.0F), PAGE_WIDTH, PAGE_HEIGHT);
        targets.add(Kind.RIBBON, 1, true, rectangleAt(PAGE_WIDTH - 20.0F, 0.0F, -0.06F), RIBBON_WIDTH, RIBBON_HEIGHT);
        float[] cursor = ndcOf(PAGE_WIDTH + 10.5F, 5.5F);

        // Act
        BookPickTarget picked = targets.pickNearest(sceneToClip(), cursor[0], cursor[1]);

        // Assert
        assertNotNull(picked);
        assertEquals(Kind.RIBBON, picked.getKind());
        assertEquals(1, picked.getIndex());
        assertTrue(picked.isClickable());
    }

    @Test
    void pickNearest_reportsThePointHitInTheNearestTargetsFrame() {
        // Arrange: two targets side by side, the cursor over the second, whose frame starts 200 units over
        BookPickTargets targets = new BookPickTargets(4);
        targets.add(Kind.PAGE, 0, false, rectangleAt(0.0F, 0.0F, 0.0F), PAGE_WIDTH, PAGE_HEIGHT);
        targets.add(Kind.PAGE, 1, false, rectangleAt(200.0F, 0.0F, 0.0F), PAGE_WIDTH, PAGE_HEIGHT);
        float[] cursor = ndcOf(237.5F, 40.5F);

        // Act
        BookPickTarget picked = targets.pickNearest(sceneToClip(), cursor[0], cursor[1]);

        // Assert: a hit left in the first target's frame would read 237.5
        assertNotNull(picked);
        assertEquals(1, picked.getIndex());
        assertEquals(37.5, targets.getNearestHit().getLocalX(), LOCAL_TOLERANCE);
        assertEquals(40.5, targets.getNearestHit().getLocalY(), LOCAL_TOLERANCE);
    }

    @Test
    void pickNearest_misses_afterClear() {
        // Arrange: a target under the cursor, then cleared as the book starts moving
        BookPickTargets targets = new BookPickTargets(2);
        targets.add(Kind.RIBBON, 0, true, rectangleAt(0.0F, 0.0F, 0.0F), RIBBON_WIDTH, RIBBON_HEIGHT);
        targets.clear();
        float[] cursor = ndcOf(10.5F, 5.5F);

        // Act
        BookPickTarget picked = targets.pickNearest(sceneToClip(), cursor[0], cursor[1]);

        // Assert: stale targets would take clicks while the book moves
        assertNull(picked);
    }

    @Test
    void add_replacesTheTargetsOfAnEarlierFill() {
        // Arrange
        BookPickTargets targets = new BookPickTargets(2);
        targets.add(Kind.RIBBON, 0, true, rectangleAt(0.0F, 0.0F, 0.0F), RIBBON_WIDTH, RIBBON_HEIGHT);
        targets.clear();
        targets.add(Kind.CLASP, 0, true, rectangleAt(300.0F, 0.0F, 0.0F), RIBBON_WIDTH, RIBBON_HEIGHT);
        float[] overFirst = ndcOf(10.5F, 5.5F);
        float[] overSecond = ndcOf(310.5F, 5.5F);

        // Act
        BookPickTarget atFirst = targets.pickNearest(sceneToClip(), overFirst[0], overFirst[1]);
        BookPickTarget atSecond = targets.pickNearest(sceneToClip(), overSecond[0], overSecond[1]);

        // Assert: a stale slot would still report a hit at the old ribbon position
        assertNull(atFirst);
        assertNotNull(atSecond);
        assertSame(Kind.CLASP, atSecond.getKind());
    }

    @Test
    void add_refuses_whenTheListIsFull() {
        // Arrange
        BookPickTargets targets = new BookPickTargets(1);
        targets.add(Kind.RIBBON, 0, true, rectangleAt(0.0F, 0.0F, 0.0F), RIBBON_WIDTH, RIBBON_HEIGHT);

        // Act and assert: dropping the overflow silently would leave a part unclickable
        assertThrows(IllegalStateException.class,
                () -> targets.add(Kind.RIBBON, 1, true, rectangleAt(0.0F, 0.0F, 0.0F), RIBBON_WIDTH, RIBBON_HEIGHT));
    }

}
