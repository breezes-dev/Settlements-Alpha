package dev.breezes.settlements.presentation.ui.pages;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ItemDecoratorHandler;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Arrays;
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

    private static final int EDGES_PER_CLIP = 4;
    private static final int INITIAL_CLIP_STACK_CAPACITY = 4;
    private static final Vector3f NO_OFFSET = new Vector3f();

    private final RenderTarget target;
    private final int pageWidth;
    private final int pageHeight;

    /**
     * The active clips in page-local GUI px, innermost last. Each clip stores its left, top, right, and bottom edges
     * in that order. Capacity grows only when the next clip would exceed it.
     */
    private int[] clipEdges = new int[EDGES_PER_CLIP * INITIAL_CLIP_STACK_CAPACITY];

    private int clipDepth;

    /**
     * The texture of the ground last drawn on this canvas, or null before one is drawn.
     */
    @Nullable
    private ResourceLocation groundTexture;

    private boolean groundMirrored;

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
        int left = minX;
        int top = minY;
        int right = maxX;
        int bottom = maxY;
        if (this.clipDepth > 0) {
            int enclosingClipEdgeOffset = EDGES_PER_CLIP * (this.clipDepth - 1);
            left = Math.max(left, this.clipEdges[enclosingClipEdgeOffset]);
            top = Math.max(top, this.clipEdges[enclosingClipEdgeOffset + 1]);
            right = Math.min(right, this.clipEdges[enclosingClipEdgeOffset + 2]);
            bottom = Math.min(bottom, this.clipEdges[enclosingClipEdgeOffset + 3]);
            if (left >= right || top >= bottom) {
                left = 0;
                top = 0;
                right = 0;
                bottom = 0;
            }
        }
        if (EDGES_PER_CLIP * (this.clipDepth + 1) > this.clipEdges.length) {
            this.clipEdges = Arrays.copyOf(this.clipEdges, this.clipEdges.length * 2);
        }
        int newClipEdgeOffset = EDGES_PER_CLIP * this.clipDepth;
        this.clipEdges[newClipEdgeOffset] = left;
        this.clipEdges[newClipEdgeOffset + 1] = top;
        this.clipEdges[newClipEdgeOffset + 2] = right;
        this.clipEdges[newClipEdgeOffset + 3] = bottom;
        this.clipDepth++;
        this.applyClip();
    }

    /**
     * Returns to the clip in force before the latest enableScissor.
     *
     * @throws IllegalStateException if no clip is in force
     */
    @Override
    public void disableScissor() {
        // A direct check avoids allocating an empty varargs array on each pop
        if (this.clipDepth == 0) {
            throw new IllegalStateException("Page canvas clip stack underflow");
        }
        this.clipDepth--;
        this.applyClip();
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

    /**
     * Draws a living entity with vanilla's inventory renderer, clipped to a square and without its shadow or hitbox. It
     * draws at once, over whatever is in the square.
     * <p>
     * Even when the entity's drawing throws, it leaves the pose, the clip, and the game's rendering settings as they
     * were, vanilla's lights for GUI items set, and the page target bound for writing with its viewport. Part of the
     * entity may then be drawn.
     *
     * @param left           the page x of the square's left edge
     * @param top            the page y of the square's top edge
     * @param size           the square's side in page px
     * @param feetX          the entity's middle, in page px right of the square's left edge
     * @param feetY          the entity's feet, in page px below the square's top edge
     * @param pixelsPerBlock the size of one block in page px
     * @param view           the turn from the entity's own frame to the page's, whose y runs down
     */
    public void renderEntity(@Nonnull LivingEntity entity,
                             int left,
                             int top,
                             int size,
                             float feetX,
                             float feetY,
                             float pixelsPerBlock,
                             @Nonnull Quaternionf view) {
        Minecraft minecraft = Minecraft.getInstance();
        EntityRenderDispatcher entityRenderDispatcher = minecraft.getEntityRenderDispatcher();
        OptionInstance<GraphicsStatus> graphicsMode = minecraft.options.graphicsMode();
        boolean hitBoxesBefore = entityRenderDispatcher.shouldRenderHitBoxes();
        GraphicsStatus graphicsModeBefore = graphicsMode.get();
        PoseStack.Pose poseBefore = this.pose().last();

        this.enableScissor(left, top, left + size, top + size);
        entityRenderDispatcher.setRenderHitBoxes(false);
        try {
            InventoryScreen.renderEntityInInventory(this, left + feetX, top + feetY, pixelsPerBlock, NO_OFFSET, view,
                    null, entity);
        } catch (RuntimeException exception) {
            try {
                // What the entity batched before it failed belongs inside the clip
                this.flush();
            } catch (RuntimeException unfinishedBatch) {
                exception.addSuppressed(unfinishedBatch);
            }
            throw exception;
        } finally {
            // Vanilla restores its own changes only after a draw that succeeds
            while (this.pose().last() != poseBefore) {
                this.pose().popPose();
            }
            if (graphicsMode.get() != graphicsModeBefore) {
                graphicsMode.set(graphicsModeBefore);
            }
            entityRenderDispatcher.setRenderShadow(true);
            entityRenderDispatcher.setRenderHitBoxes(hitBoxesBefore);
            Lighting.setupFor3DItems();
            // Under Fabulous graphics, an entity's render type can leave the main target bound and divert later draws
            this.target.bindWrite(true);
            this.disableScissor();
        }
    }

    /**
     * Draws a durability bar where vanilla draws one, then the item decorators NeoForge registers for the item. It
     * draws neither the stack's count nor the local player's cooldown on it. Leaves the page target bound for writing
     * with its viewport.
     */
    public void renderItemBarAndDecorators(@Nonnull Font font, @Nonnull ItemStack stack, int x, int y) {
        if (stack.isBarVisible()) {
            int barLeft = x + 2;
            int barTop = y + 13;
            this.fill(RenderType.guiOverlay(), barLeft, barTop, barLeft + 13, barTop + 2, 0xFF000000);
            this.fill(RenderType.guiOverlay(), barLeft, barTop, barLeft + stack.getBarWidth(), barTop + 1,
                    stack.getBarColor() | 0xFF000000);
        }
        ItemDecoratorHandler.of(stack).render(this, font, stack, x, y);
        // A decorator can leave the main target bound and divert later page draws
        this.target.bindWrite(true);
    }

    /**
     * Draws the page's ground over the whole page and remembers it for {@link #fadeTowardGround}.
     *
     * @param texture  the ground's texture, as large as the page
     * @param mirrored whether the ground is flipped left to right
     */
    public void drawGround(@Nonnull ResourceLocation texture, boolean mirrored) {
        this.groundTexture = texture;
        this.groundMirrored = mirrored;
        this.blitGround();
    }

    /**
     * Lays the ground drawn by {@link #drawGround} back over a page rectangle, fading whatever was drawn there toward
     * it. Bare ground in the rectangle keeps its color, because each of its pixels is blended with itself. Leaves the
     * default blend function selected, blending disabled, the shader color white, and depth testing on.
     *
     * @param groundOpacity how much of the ground covers the rectangle, from 0 (no change) to 1 (the ground alone)
     * @throws IllegalStateException if no ground has been drawn on this canvas
     */
    public void fadeTowardGround(int left, int top, int right, int bottom, float groundOpacity) {
        // A direct check avoids allocating an empty varargs array on each fade
        if (this.groundTexture == null) {
            throw new IllegalStateException("No ground has been drawn on this page canvas");
        }
        // Setting the clip also flushes batched drawing, so the fade lands on top of it
        this.enableScissor(left, top, right, bottom);
        RenderSystem.enableBlend();
        // The default alpha factors would replace the page's alpha with the fade's alpha
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        // The ground sits at depth zero, beneath the depth the items already drawn here have written
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, groundOpacity);
        this.blitGround();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        this.disableScissor();
    }

    @Override
    public boolean containsPointInScissor(int x, int y) {
        if (this.clipDepth == 0) {
            return true;
        }
        int innermostClipEdgeOffset = EDGES_PER_CLIP * (this.clipDepth - 1);
        return x >= this.clipEdges[innermostClipEdgeOffset] && x < this.clipEdges[innermostClipEdgeOffset + 2]
                && y >= this.clipEdges[innermostClipEdgeOffset + 1] && y < this.clipEdges[innermostClipEdgeOffset + 3];
    }

    private void blitGround() {
        // A negative u width samples the texture leftward from its right edge, mirroring the paper texel for texel
        float u = this.groundMirrored ? this.pageWidth : 0.0F;
        int uWidth = this.groundMirrored ? -this.pageWidth : this.pageWidth;
        this.blit(this.groundTexture, 0, 0, this.pageWidth, this.pageHeight, u, 0.0F, uWidth, this.pageHeight,
                this.pageWidth, this.pageHeight);
    }

    /**
     * Applies the innermost clip or disables scissoring when no clip is in force.
     */
    private void applyClip() {
        // Drawing already batched was made under the previous clip
        this.flush();
        if (this.clipDepth == 0) {
            RenderSystem.disableScissor();
            return;
        }

        double devicePixelsPerUnitX = (double) this.target.width / this.pageWidth;
        double devicePixelsPerUnitY = (double) this.target.height / this.pageHeight;
        int innermostClipEdgeOffset = EDGES_PER_CLIP * (this.clipDepth - 1);
        int left = (int) Math.round(this.clipEdges[innermostClipEdgeOffset] * devicePixelsPerUnitX);
        int right = (int) Math.round(this.clipEdges[innermostClipEdgeOffset + 2] * devicePixelsPerUnitX);
        // GL counts scissor rows up from the target's bottom edge
        int bottom = this.target.height
                - (int) Math.round(this.clipEdges[innermostClipEdgeOffset + 3] * devicePixelsPerUnitY);
        int top = this.target.height
                - (int) Math.round(this.clipEdges[innermostClipEdgeOffset + 1] * devicePixelsPerUnitY);
        RenderSystem.enableScissor(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
    }

}
