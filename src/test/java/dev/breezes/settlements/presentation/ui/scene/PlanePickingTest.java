package dev.breezes.settlements.presentation.ui.scene;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanePickingTest {

    private static final float RECTANGLE_WIDTH = 162.0F;
    private static final float RECTANGLE_HEIGHT = 200.0F;
    private static final float TILT_RADIANS = (float) Math.toRadians(16.0);
    private static final double LOCAL_TOLERANCE = 1.0e-3;
    /**
     * A power of two, so scaling by it or its inverse rounds nothing.
     */
    private static final float EXACT_LOCAL_UNITS_PER_NDC_UNIT = 128.0F;

    /**
     * A rectangle tilted about its middle line and centered on the scene's origin.
     */
    private static Matrix4f tiltedRectangleToScene() {
        return new Matrix4f()
                .rotateX(TILT_RADIANS)
                .translate(-RECTANGLE_WIDTH / 2.0F, -RECTANGLE_HEIGHT / 2.0F, 0.0F);
    }

    /**
     * A GUI-style orthographic projection: y down, a deep depth range, and the scene's origin at the screen's center.
     */
    private static Matrix4f guiOrthographicRectangleToClip() {
        Matrix4f projection = new Matrix4f().setOrtho(0.0F, 640.0F, 360.0F, 0.0F, 1000.0F, 21000.0F);
        Matrix4f sceneToEye = new Matrix4f().translation(320.0F, 180.0F, -7000.0F);
        return projection.mul(sceneToEye).mul(tiltedRectangleToScene());
    }

    /**
     * A perspective camera looking at the scene's plane from in front, with the scene's y down.
     */
    private static Matrix4f perspectiveRectangleToClip() {
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(30.0), 16.0F / 9.0F, 300.0F, 1000.0F);
        Matrix4f sceneToEye = new Matrix4f().translation(0.0F, 0.0F, -640.0F).scale(1.0F, -1.0F, 1.0F);
        return projection.mul(sceneToEye).mul(tiltedRectangleToScene());
    }

    /**
     * Where a point in the rectangle's frame lands on screen, projected forward through the same matrix.
     */
    private static Vector4f cursorOver(Matrix4f localToClip, float localX, float localY) {
        Vector4f clip = localToClip.transform(new Vector4f(localX, localY, 0.0F, 1.0F));
        return clip.div(clip.w);
    }

    @Test
    void pickRectangle_findsThePointUnderTheCursor_underGuiOrthographic() {
        // Arrange: the center of page pixel (37, 120)
        Matrix4f localToClip = guiOrthographicRectangleToClip();
        Vector4f cursor = cursorOver(localToClip, 37.5F, 120.5F);

        // Act
        PlanePicking.RectangleHit hit = new PlanePicking.RectangleHit();
        boolean hits = new PlanePicking().pickRectangle(localToClip, cursor.x, cursor.y, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, hit);

        // Assert: a lost y flip or a misread tilt lands on another pixel
        assertTrue(hits);
        assertEquals(37.5, hit.getLocalX(), LOCAL_TOLERANCE);
        assertEquals(120.5, hit.getLocalY(), LOCAL_TOLERANCE);
    }

    @Test
    void pickRectangle_findsThePointUnderTheCursor_underPerspective() {
        // Arrange: a pixel near the far top edge, where perspective narrows the page the most
        Matrix4f localToClip = perspectiveRectangleToClip();
        Vector4f cursor = cursorOver(localToClip, 150.5F, 3.5F);

        // Act
        PlanePicking.RectangleHit hit = new PlanePicking.RectangleHit();
        boolean hits = new PlanePicking().pickRectangle(localToClip, cursor.x, cursor.y, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, hit);

        // Assert: skipping the perspective divide when unprojecting slides the hit off this pixel
        assertTrue(hits);
        assertEquals(150.5, hit.getLocalX(), LOCAL_TOLERANCE);
        assertEquals(3.5, hit.getLocalY(), LOCAL_TOLERANCE);
    }

    @Test
    void pickRectangle_misses_whenTheCursorIsPastTheRectanglesEdge() {
        // Arrange: a point on the rectangle's plane, just past its right edge
        Matrix4f localToClip = perspectiveRectangleToClip();
        Vector4f cursor = cursorOver(localToClip, RECTANGLE_WIDTH + 0.5F, 100.0F);

        // Act
        PlanePicking.RectangleHit hit = new PlanePicking.RectangleHit();
        boolean hits = new PlanePicking().pickRectangle(localToClip, cursor.x, cursor.y, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, hit);

        // Assert: testing only the plane, not the rectangle's bounds, would report a hit here
        assertFalse(hits);
    }

    @Test
    void pickRectangle_misses_whenTheRectangleIsBehindThePerspectiveCamera() {
        // Arrange: the camera at the eye origin looks toward -z, and the rectangle faces it from behind, at +z,
        // centered on the line through the screen's center
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(30.0), 16.0F / 9.0F, 300.0F, 1000.0F);
        Matrix4f rectangleToEye = new Matrix4f().translation(-RECTANGLE_WIDTH / 2.0F, -RECTANGLE_HEIGHT / 2.0F, 100.0F);
        Matrix4f localToClip = projection.mul(rectangleToEye);

        // Act
        PlanePicking.RectangleHit hit = new PlanePicking.RectangleHit();
        boolean hits = new PlanePicking().pickRectangle(localToClip, 0.0F, 0.0F, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, hit);

        // Assert: the cursor's line, extended backward through the camera, crosses the rectangle's center
        assertFalse(hits);
    }

    @Test
    void pickRectangle_keepsTheHitShortOfTheWidth_whenTheCursorIsJustInsideTheRightEdge() {
        // Arrange: a power-of-two scale from the rectangle's frame to clip space, so unprojecting is exact, and the
        // cursor one float step left of the right edge, which puts the hit a quarter of a float step short of it
        Matrix4f localToClip = new Matrix4f()
                .translation(-1.0F, -1.0F, 0.0F)
                .scale(1.0F / EXACT_LOCAL_UNITS_PER_NDC_UNIT, 1.0F / EXACT_LOCAL_UNITS_PER_NDC_UNIT, 1.0F);
        float cursorNdcX = Math.nextDown(RECTANGLE_WIDTH / EXACT_LOCAL_UNITS_PER_NDC_UNIT - 1.0F);
        float cursorNdcY = (RECTANGLE_HEIGHT / 2.0F) / EXACT_LOCAL_UNITS_PER_NDC_UNIT - 1.0F;

        // Act
        PlanePicking.RectangleHit hit = new PlanePicking.RectangleHit();
        boolean hits = new PlanePicking().pickRectangle(localToClip, cursorNdcX, cursorNdcY, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, hit);

        // Assert: narrowing the hit to float rounds it up onto the right edge, a column past the rectangle's last
        assertTrue(hits);
        assertTrue(hit.getLocalX() < RECTANGLE_WIDTH);
    }

    @Test
    void pickRectangle_misses_whenTheRectangleLiesPastTheFarPlane() {
        // Arrange: the camera at the eye origin looks toward -z with its far plane at 3000, and the rectangle faces it
        // at 5000, centered on the line through the screen's center
        Matrix4f projection = new Matrix4f().setOrtho(-320.0F, 320.0F, -180.0F, 180.0F, 1000.0F, 3000.0F);
        Matrix4f rectangleToEye = new Matrix4f()
                .translation(-RECTANGLE_WIDTH / 2.0F, -RECTANGLE_HEIGHT / 2.0F, -5000.0F);
        Matrix4f localToClip = projection.mul(rectangleToEye);

        // Act
        PlanePicking.RectangleHit hit = new PlanePicking.RectangleHit();
        boolean hits = new PlanePicking().pickRectangle(localToClip, 0.0F, 0.0F, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, hit);

        // Assert: the cursor's ray, extended past the far plane, crosses the center of a rectangle the camera clips away
        assertFalse(hits);
    }

    @Test
    void pickRectangle_misses_whenTheRayLiesInTheRectanglesPlane() {
        // Arrange: the rectangle stands edge-on along the view axis, its plane through the screen's middle row; the
        // matrix is built entry by entry so its zeros are exact
        Matrix4f projection = new Matrix4f().setOrtho(-320.0F, 320.0F, -180.0F, 180.0F, 1000.0F, 3000.0F);
        Matrix4f edgeOnRectangleToEye = new Matrix4f()
                .m11(0.0F).m12(1.0F)
                .m21(-1.0F).m22(0.0F)
                .m30(-RECTANGLE_WIDTH / 2.0F).m31(0.0F).m32(-2000.0F);
        Matrix4f localToClip = projection.mul(edgeOnRectangleToEye);

        // Act
        PlanePicking.RectangleHit hit = new PlanePicking.RectangleHit();
        boolean hits = new PlanePicking().pickRectangle(localToClip, 0.0F, 0.0F, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, hit);

        // Assert: the ray never crosses the plane, and dividing by its zero crossing yields NaN, which every bound
        // check written as a plain comparison lets through
        assertFalse(hits);
    }


    @Test
    void pickRectangle_reportsASmallerRayParameter_forTheRectangleNearerTheViewer() {
        // Arrange: two rectangles in one scene, the second 20 units nearer the camera, both under the cursor
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(30.0), 16.0F / 9.0F, 300.0F, 1000.0F);
        Matrix4f sceneToEye = new Matrix4f().translation(0.0F, 0.0F, -640.0F);
        Matrix4f farToClip = new Matrix4f(projection).mul(sceneToEye)
                .translate(-RECTANGLE_WIDTH / 2.0F, -RECTANGLE_HEIGHT / 2.0F, 0.0F);
        Matrix4f nearToClip = new Matrix4f(projection).mul(sceneToEye)
                .translate(-RECTANGLE_WIDTH / 2.0F, -RECTANGLE_HEIGHT / 2.0F, 20.0F);
        PlanePicking.RectangleHit farHit = new PlanePicking.RectangleHit();
        PlanePicking.RectangleHit nearHit = new PlanePicking.RectangleHit();
        PlanePicking picking = new PlanePicking();

        // Act
        boolean farHitFound = picking.pickRectangle(farToClip, 0.0F, 0.0F, RECTANGLE_WIDTH, RECTANGLE_HEIGHT, farHit);
        boolean nearHitFound = picking.pickRectangle(nearToClip, 0.0F, 0.0F, RECTANGLE_WIDTH, RECTANGLE_HEIGHT,
                nearHit);

        // Assert: a parameter that is not ordered by depth lets a rectangle behind another win the pick. Both casts
        // must hit, since a miss leaves its holder unwritten and could pass the ordering by chance
        assertTrue(farHitFound, "The far rectangle is missed");
        assertTrue(nearHitFound, "The near rectangle is missed");
        assertTrue(nearHit.getRayParameter() < farHit.getRayParameter());
    }

}
