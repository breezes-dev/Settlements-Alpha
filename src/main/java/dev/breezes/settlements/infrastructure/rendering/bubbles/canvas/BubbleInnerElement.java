package dev.breezes.settlements.infrastructure.rendering.bubbles.canvas;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.infrastructure.rendering.bubbles.BubbleBoundingBox;
import dev.breezes.settlements.infrastructure.rendering.bubbles.RenderParameter;
import org.joml.Matrix4f;

import javax.annotation.Nonnull;

public interface BubbleInnerElement {

    void render(@Nonnull RenderParameter parameter, @Nonnull PoseStack poseStack, @Nonnull Matrix4f bubblePose);

    BubbleBoundingBox getBoundingBox();

    /**
     * How far the bubble is raised for this content, in blocks, so that taller content grows upward.
     */
    float getLift();

    void preRender(@Nonnull RenderParameter parameter);

    BubbleInnerElement copy();

}
