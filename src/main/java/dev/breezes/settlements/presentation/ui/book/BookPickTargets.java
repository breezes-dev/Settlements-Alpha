package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.scene.PlanePicking;
import lombok.Getter;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The rectangles the cursor can be over while the book rests, and the cast that finds the nearest one under it. The
 * list is empty while the book moves.
 * <p>
 * Slots, matrices, and hit holders are allocated once. A cast and a rebuild allocate nothing, hit or miss.
 */
final class BookPickTargets {

    private final BookPickTarget[] slots;
    private int count;

    private final PlanePicking planePicking = new PlanePicking();
    private final Matrix4f localToClip = new Matrix4f();
    private final PlanePicking.RectangleHit candidateHit = new PlanePicking.RectangleHit();

    /**
     * Where the nearest target of the last cast was hit, in that target's frame. Meaningful only after a cast that
     * returned a target.
     */
    @Getter
    private final PlanePicking.RectangleHit nearestHit = new PlanePicking.RectangleHit();

    /**
     * @param capacity the most targets the list holds
     */
    BookPickTargets(int capacity) {
        this.slots = new BookPickTarget[capacity];
        for (int slotIndex = 0; slotIndex < capacity; slotIndex++) {
            this.slots[slotIndex] = new BookPickTarget();
        }
    }

    /**
     * Empties the list, so every cast misses until targets are added again.
     */
    void clear() {
        this.count = 0;
    }

    /**
     * Adds a target after those already listed.
     *
     * @throws IllegalStateException if the list is full
     */
    void add(@Nonnull BookPickTarget.Kind kind,
             int index,
             boolean clickable,
             @Nonnull Matrix4fc localToScene,
             float width,
             float height) {
        if (this.count == this.slots.length) {
            // Checked by hand, since a validator's message arguments would allocate on every add
            throw new IllegalStateException("The book's pick targets are full at " + this.slots.length);
        }
        this.slots[this.count].set(kind, index, clickable, localToScene, width, height);
        this.count++;
    }

    /**
     * Finds the listed target the cursor's ray meets nearest the viewer, and where it meets it.
     *
     * @param sceneToClip the scene's frame to clip space, as the last frame was drawn
     * @param cursorNdcX  the cursor in normalized device coordinates, -1 at the left edge to 1 at the right
     * @param cursorNdcY  the cursor in normalized device coordinates, -1 at the bottom edge to 1 at the top
     * @return the nearest target, with {@link #getNearestHit()} holding the point; null when the ray meets none
     */
    @Nullable
    BookPickTarget pickNearest(@Nonnull Matrix4fc sceneToClip, float cursorNdcX, float cursorNdcY) {
        BookPickTarget nearest = null;
        for (int slotIndex = 0; slotIndex < this.count; slotIndex++) {
            BookPickTarget target = this.slots[slotIndex];
            this.localToClip.set(sceneToClip).mul(target.getLocalToScene());
            boolean hit = this.planePicking.pickRectangle(this.localToClip, cursorNdcX, cursorNdcY,
                    target.getWidth(), target.getHeight(), this.candidateHit);
            if (hit && (nearest == null
                    || this.candidateHit.getRayParameter() < this.nearestHit.getRayParameter())) {
                nearest = target;
                this.nearestHit.set(this.candidateHit);
            }
        }
        return nearest;
    }

}
