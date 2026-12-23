package dev.breezes.settlements.infrastructure.rendering.bubbles.canvas;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.rendering.bubbles.BubbleBoundingBox;
import dev.breezes.settlements.infrastructure.rendering.bubbles.RenderParameter;
import dev.breezes.settlements.infrastructure.rendering.bubbles.texture.AnimatedFrameTexture;
import lombok.Builder;
import org.joml.Matrix4f;

import javax.annotation.Nonnull;

public class AnimatedSpriteElement implements BubbleInnerElement {

    private static final int RENDER_SIZE = 16;
    private static final int BOUNDARY_SIZE = 12;

    private final AnimatedFrameTexture texture;
    private final ClockTicks frameDuration;

    /**
     * The villager's age in ticks when the sprite was first drawn, or NaN until then. Kept per element so concurrent
     * bubbles do not play in step.
     */
    private double firstDrawnAge = Double.NaN;

    @Builder
    public AnimatedSpriteElement(@Nonnull AnimatedFrameTexture texture, @Nonnull ClockTicks frameDuration) {
        this.texture = texture;
        this.frameDuration = frameDuration;
    }

    @Override
    public void preRender(@Nonnull RenderParameter parameter) {
    }

    @Override
    public void render(@Nonnull RenderParameter parameter, @Nonnull PoseStack bubblePoseStack, @Nonnull Matrix4f bubblePose) {
        this.texture.drawFrame(
                this.frameIndexAt(parameter.getEntity().tickCount + parameter.getPartialTick()),
                parameter.getBuffer(),
                bubblePose,
                -RENDER_SIZE / 2.0F,
                -RENDER_SIZE / 2.0F,
                RENDER_SIZE,
                RENDER_SIZE,
                BubbleRenderLayer.FOREGROUND_NORMAL,
                parameter.getPackedLight(),
                1.0F);
    }

    /**
     * Returns the frame to draw when the villager is the given age in ticks.
     */
    private int frameIndexAt(double age) {
        if (this.texture.getFrameCount() <= 1 || this.frameDuration.getTicks() <= 0) {
            return 0;
        }

        if (Double.isNaN(this.firstDrawnAge)) {
            this.firstDrawnAge = age;
        }
        return (int) ((age - this.firstDrawnAge) / this.frameDuration.getTicks()) % this.texture.getFrameCount();
    }

    @Override
    public BubbleBoundingBox getBoundingBox() {
        return BubbleBoundingBox.builder()
                .width(BOUNDARY_SIZE)
                .height(BOUNDARY_SIZE)
                .build();
    }

    @Override
    public float getLift() {
        return 0.0F;
    }

    @Override
    public BubbleInnerElement copy() {
        return AnimatedSpriteElement.builder()
                .texture(this.texture)
                .frameDuration(this.frameDuration)
                .build();
    }

}
