package dev.breezes.settlements.infrastructure.rendering.bubbles.canvas;

import dev.breezes.settlements.domain.world.location.Location;
import dev.breezes.settlements.infrastructure.rendering.bubbles.RenderParameter;
import lombok.Builder;

import javax.annotation.Nonnull;

public class DefaultSpeechBubble implements SpeechBubble {

    private final BubbleBoundaryElement bubbleElement;

    /**
     * Maximum distance (squared) from the bubble that a player can see it
     */
    private final double visibilitySquared;

    @Builder
    protected DefaultSpeechBubble(@Nonnull BubbleBoundaryElement bubbleElement, double visibilityBlocks) {
        this.bubbleElement = bubbleElement;
        this.visibilitySquared = Math.pow(visibilityBlocks, 2);
    }

    @Override
    public void render(@Nonnull RenderParameter parameter, double raisedBy) {
        Location location = Location.fromEntity(parameter.getObserver(), true);
        if (location.distanceSquared(parameter.getEntity()) > this.visibilitySquared) {
            return;
        }

        this.bubbleElement.render(parameter, raisedBy);
    }

    @Override
    public double getTop() {
        return this.bubbleElement.getTop();
    }

    @Override
    public double getBottom() {
        return this.bubbleElement.getBottom();
    }

}
