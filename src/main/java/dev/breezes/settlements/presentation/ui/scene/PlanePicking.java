package dev.breezes.settlements.presentation.ui.scene;

import lombok.Getter;
import org.joml.Matrix4d;
import org.joml.Matrix4fc;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

/**
 * Casts the cursor's ray onto rectangles that lie in their own frame's plane z 0, spanning (0, 0) to (width, height).
 * <p>
 * It keeps its matrix and points between casts, so a cast allocates nothing, hit or miss. One instance serves one
 * thread at a time.
 */
public final class PlanePicking {

    /**
     * A point on a rectangle, in the rectangle's own frame, written by a cast that hits.
     */
    @Getter
    public static final class RectangleHit {

        private double localX;
        private double localY;

        /**
         * Where along the ray the rectangle's plane lies, from 0 at the near plane to 1 at the far plane. Hits on
         * rectangles in different frames, cast with the same ray, compare by it: the smaller lies nearer the viewer.
         */
        private double rayParameter;

        /**
         * Copies another hit's values into this one.
         */
        public void set(@Nonnull RectangleHit other) {
            this.localX = other.localX;
            this.localY = other.localY;
            this.rayParameter = other.rayParameter;
        }

    }

    private final Matrix4d clipToLocal = new Matrix4d();
    private final Vector3d nearPoint = new Vector3d();
    private final Vector3d farPoint = new Vector3d();

    /**
     * Finds where the cursor's ray meets the rectangle. The ray runs from the cursor's point on the near plane to its
     * point on the far plane, both unprojected through the matrix the rectangle was drawn with.
     *
     * @param localToClip the rectangle's frame to clip space
     * @param cursorNdcX  the cursor in normalized device coordinates, -1 at the left edge to 1 at the right
     * @param cursorNdcY  the cursor in normalized device coordinates, -1 at the bottom edge to 1 at the top
     * @param hit         receives the point hit, with x in [0, width) and y in [0, height); left as it was on a miss
     * @return whether the ray hits the rectangle; false when it misses, runs parallel to the rectangle's plane, or
     * meets the plane in front of the near plane or past the far plane
     */
    public boolean pickRectangle(@Nonnull Matrix4fc localToClip,
                                 float cursorNdcX,
                                 float cursorNdcY,
                                 float width,
                                 float height,
                                 @Nonnull RectangleHit hit) {
        // Double precision keeps the hit within a fraction of a pixel across a GUI depth range of tens of thousands
        this.clipToLocal.set(localToClip).invert();
        this.clipToLocal.transformProject(cursorNdcX, cursorNdcY, -1.0, this.nearPoint);
        this.clipToLocal.transformProject(cursorNdcX, cursorNdcY, 1.0, this.farPoint);

        double rayParameter = this.nearPoint.z / (this.nearPoint.z - this.farPoint.z);
        // Written to also reject NaN, which a ray lying in the plane or a singular matrix produces. Below 0 the plane
        // lies in front of the near plane, which for a perspective camera includes everything behind it
        if (!(rayParameter >= 0.0 && rayParameter <= 1.0)) {
            return false;
        }

        double hitX = this.nearPoint.x + rayParameter * (this.farPoint.x - this.nearPoint.x);
        double hitY = this.nearPoint.y + rayParameter * (this.farPoint.y - this.nearPoint.y);
        if (!(hitX >= 0.0 && hitX < width && hitY >= 0.0 && hitY < height)) {
            return false;
        }

        // Kept in double: narrowing to float can round a hit just short of the width or height up onto it
        hit.localX = hitX;
        hit.localY = hitY;
        hit.rayParameter = rayParameter;
        return true;
    }

}
