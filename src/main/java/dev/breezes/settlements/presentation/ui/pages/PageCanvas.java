package dev.breezes.settlements.presentation.ui.pages;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * GUI graphics aimed at a page's render target. It draws in page-local GUI px, with (0, 0) at the page's top-left
 * corner, spread over all of the target's pixels.
 * <p>
 * Its width, height, and scissor belong to the page, never to the window: a scissor rectangle is given in page-local
 * GUI px, unaffected by the pose, and clips the target's own pixels.
 */
@ClientSide
public final class PageCanvas extends GuiGraphics {

    private final RenderTarget target;
    private final int pageWidth;
    private final int pageHeight;
    private final Deque<ScreenRectangle> clipStack = new ArrayDeque<>();

    private PageCanvas(@Nonnull Minecraft minecraft,
                       @Nonnull MultiBufferSource.BufferSource bufferSource,
                       @Nonnull RenderTarget target,
                       int pageWidth,
                       int pageHeight) {
        super(minecraft, bufferSource);
        this.target = target;
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
    }

    /**
     * Clears the target's color and depth, then runs the drawing on a canvas spanning it.
     * <p>
     * The enclosing graphics' pending drawing is flushed first. Afterwards the main target is bound for writing with
     * its viewport, the projection and model-view are as they were, depth testing and depth writes are on, and the
     * scissor test is off.
     *
     * @param enclosing  the graphics of the pass the canvas draws within, whose buffers the canvas shares
     * @param pageWidth  the page's width in GUI px, spread over the target's full width
     * @param pageHeight the page's height in GUI px, spread over the target's full height
     */
    public static void drawInto(@Nonnull GuiGraphics enclosing,
                                @Nonnull RenderTarget target,
                                int pageWidth,
                                int pageHeight,
                                @Nonnull Consumer<PageCanvas> drawing) {
        // Drawing the enclosing pass has batched belongs in the main target
        enclosing.flush();
        Matrix4f projectionBefore = RenderSystem.getProjectionMatrix();
        VertexSorting vertexSortingBefore = RenderSystem.getVertexSorting();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();

        target.bindWrite(true);
        // An enclosing scissor is in the window's pixels and would cut the wrong part of the page
        RenderSystem.disableScissor();
        RenderSystem.depthMask(true);
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
        RenderSystem.clearDepth(1.0);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        // Pose z from MIN_GUI_Z to MAX_GUI_Z stays visible, as under the GUI's own projection
        Matrix4f pageProjection = new Matrix4f().setOrtho(0.0F, pageWidth, pageHeight, 0.0F,
                -GuiGraphics.MAX_GUI_Z, -GuiGraphics.MIN_GUI_Z);
        RenderSystem.setProjectionMatrix(pageProjection, VertexSorting.ORTHOGRAPHIC_Z);
        modelViewStack.pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();

        try {
            PageCanvas canvas = new PageCanvas(Minecraft.getInstance(), enclosing.bufferSource(), target,
                    pageWidth, pageHeight);
            drawing.accept(canvas);
            canvas.flush();
        } finally {
            RenderSystem.disableScissor();
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projectionBefore, vertexSortingBefore);
            RenderSystem.enableDepthTest();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    /**
     * The page's width in GUI px.
     */
    @Override
    public int guiWidth() {
        return this.pageWidth;
    }

    /**
     * The page's height in GUI px.
     */
    @Override
    public int guiHeight() {
        return this.pageHeight;
    }

    /**
     * Clips drawing to the rectangle, in page-local GUI px, intersected with any clip already in force.
     */
    @Override
    public void enableScissor(int minX, int minY, int maxX, int maxY) {
        ScreenRectangle requested = new ScreenRectangle(minX, minY, maxX - minX, maxY - minY);
        ScreenRectangle enclosingClip = this.clipStack.peekLast();
        ScreenRectangle clip = enclosingClip == null
                ? requested
                : Objects.requireNonNullElse(requested.intersection(enclosingClip), ScreenRectangle.empty());
        this.clipStack.addLast(clip);
        this.applyClip(clip);
    }

    /**
     * Returns to the clip in force before the latest enableScissor.
     *
     * @throws IllegalStateException if no clip is in force
     */
    @Override
    public void disableScissor() {
        Validate.validState(!this.clipStack.isEmpty(), "Page canvas clip stack underflow");
        this.clipStack.removeLast();
        this.applyClip(this.clipStack.peekLast());
    }

    /**
     * Composites a GUI sprite over the page with source-over blending, keeping opaque destination pixels opaque.
     * Call outside managed drawing to preserve draw order. Leaves the default blend function selected and blending
     * disabled.
     */
    @Override
    public void blitSprite(@Nonnull ResourceLocation sprite, int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        // The default alpha factors would replace the page's alpha with the sprite's alpha
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        super.blitSprite(sprite, x, y, width, height);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * Draws an item with vanilla's GUI renderer. Leaves the page target bound for writing with its viewport.
     */
    @Override
    public void renderItem(@Nonnull ItemStack stack, int x, int y) {
        super.renderItem(stack, x, y);
        // Under Fabulous graphics, an item render type can leave the main target bound and divert later page draws
        this.target.bindWrite(true);
    }

    @Override
    public boolean containsPointInScissor(int x, int y) {
        ScreenRectangle clip = this.clipStack.peekLast();
        return clip == null || clip.containsPoint(x, y);
    }

    private void applyClip(@Nullable ScreenRectangle clip) {
        // Drawing already batched was made under the previous clip
        this.flush();
        if (clip == null) {
            RenderSystem.disableScissor();
            return;
        }

        double devicePixelsPerUnitX = (double) this.target.width / this.pageWidth;
        double devicePixelsPerUnitY = (double) this.target.height / this.pageHeight;
        int left = (int) Math.round(clip.left() * devicePixelsPerUnitX);
        int right = (int) Math.round(clip.right() * devicePixelsPerUnitX);
        // GL counts scissor rows up from the target's bottom edge
        int bottom = this.target.height - (int) Math.round(clip.bottom() * devicePixelsPerUnitY);
        int top = this.target.height - (int) Math.round(clip.top() * devicePixelsPerUnitY);
        RenderSystem.enableScissor(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
    }

}
