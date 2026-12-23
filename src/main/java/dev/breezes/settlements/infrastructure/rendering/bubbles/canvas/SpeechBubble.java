package dev.breezes.settlements.infrastructure.rendering.bubbles.canvas;

import dev.breezes.settlements.infrastructure.rendering.bubbles.RenderParameter;

import javax.annotation.Nonnull;

public interface SpeechBubble {

    /**
     * Draws the bubble facing the camera, above the entity.
     *
     * @param raisedBy how far to raise the bubble from its usual place, in blocks along the camera's up axis
     */
    void render(@Nonnull RenderParameter parameter, double raisedBy);

    /**
     * Returns the height of the bubble's highest point, in blocks from the anchor shared by all bubbles of an entity,
     * for a bubble raised by 0.
     */
    double getTop();

    /**
     * Returns the height of the bubble's lowest point, in blocks from the anchor shared by all bubbles of an entity, for
     * a bubble raised by 0. Negative below the anchor.
     */
    double getBottom();

}
