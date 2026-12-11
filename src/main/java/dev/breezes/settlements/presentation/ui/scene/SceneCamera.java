package dev.breezes.settlements.presentation.ui.scene;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Getter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The perspective projection and view a 3D scene in the GUI pass is drawn under, and the last frame drawn's matrices and
 * the cursor's position, which picks are cast with.
 * <p>
 * The scene's frame has its origin at the screen's center, x to the right, y up, and z toward the viewer, in GUI px.
 * One unit on the plane z 0 covers one GUI px on screen. The world camera, its field of view, and the HUD are never
 * touched.
 * <p>
 * Each frame opens with beginFrame and closes with endFrame on the render thread; between them, RenderSystem's
 * projection and model-view matrix map the scene's frame to clip space.
 */
@ClientSide
public final class SceneCamera {

    private static final float VERTICAL_FOV_DEGREES = 30.0F;
    /**
     * How far the clip planes reach in front of and behind the scene's plane, in GUI px.
     */
    private static final float CLIP_MARGIN = 320.0F;
    /**
     * The near plane's floor, as a fraction of the camera's distance. A near plane close to the camera wastes the depth
     * precision that parts lying a fraction of a pixel apart need.
     */
    private static final float MIN_NEAR_FRACTION = 0.2F;

    private final Matrix4f frameProjection = new Matrix4f();
    private final Matrix4f frameSceneToEye = new Matrix4f();
    private final Matrix4f frameSceneToClip = new Matrix4f();

    /**
     * Clip-space coordinates reused across projections.
     */
    private final Vector4f projectedPoint = new Vector4f();

    /**
     * Whether a frame has been drawn since the last forgetFrame.
     */
    @Getter
    private boolean frameDrawn;
    private boolean frameOpen;
    @Nullable
    private Matrix4f projectionBeforeFrame;
    @Nullable
    private VertexSorting vertexSortingBeforeFrame;

    /**
     * Opens a frame: flushes the GUI's pending drawing, sets the projection and model-view for the scene, clears the
     * depth buffer, and turns depth testing on. Its matrices become the last frame drawn, which picks read until the
     * next frame or forgetFrame.
     *
     * @param guiGraphics the GUI pass's graphics
     * @throws IllegalStateException if a frame is already open
     */
    public void beginFrame(@Nonnull GuiGraphics guiGraphics) {
        // Plain branches, since a frame opens and closes every frame and Validate would allocate its arguments
        if (this.frameOpen) {
            throw new IllegalStateException("A scene frame is already open");
        }
        Window window = Minecraft.getInstance().getWindow();

        // Drawing the GUI has batched belongs under the GUI's projection
        guiGraphics.flush();
        // Kept by reference: RenderSystem replaces its projection rather than mutating it, and its single backup slot
        // may belong to an enclosing caller
        this.projectionBeforeFrame = RenderSystem.getProjectionMatrix();
        this.vertexSortingBeforeFrame = RenderSystem.getVertexSorting();

        double halfFovRadians = Math.toRadians(VERTICAL_FOV_DEGREES / 2.0);
        // At this distance the visible height on the scene's plane is the GUI's height, so one unit covers one GUI px
        float distance = (float) (window.getHeight() / (2.0 * window.getGuiScale() * Math.tan(halfFovRadians)));
        float near = Math.max(distance - CLIP_MARGIN, distance * MIN_NEAR_FRACTION);
        float far = distance + CLIP_MARGIN;
        this.frameProjection.setPerspective((float) (2.0 * halfFovRadians),
                (float) window.getWidth() / window.getHeight(), near, far);
        this.frameSceneToEye.translation(0.0F, 0.0F, -distance);
        this.frameSceneToClip.set(this.frameProjection).mul(this.frameSceneToEye);
        RenderSystem.setProjectionMatrix(this.frameProjection, VertexSorting.DISTANCE_TO_ORIGIN);

        RenderSystem.getModelViewStack().pushMatrix().set(this.frameSceneToEye);
        RenderSystem.applyModelViewMatrix();
        // The GUI layers beneath leave depth behind, which would hide parts of the scene
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();

        this.frameOpen = true;
        this.frameDrawn = true;
    }

    /**
     * Closes the frame, restoring the projection and model-view the GUI pass had before it. Depth testing stays on.
     *
     * @throws IllegalStateException if no frame is open
     */
    public void endFrame() {
        if (!this.frameOpen) {
            throw new IllegalStateException("No scene frame is open");
        }

        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(this.projectionBeforeFrame, this.vertexSortingBeforeFrame);

        this.projectionBeforeFrame = null;
        this.vertexSortingBeforeFrame = null;
        this.frameOpen = false;
    }

    /**
     * Drops the last frame drawn, so picks miss until a frame is drawn again.
     */
    public void forgetFrame() {
        this.frameDrawn = false;
    }

    /**
     * The last frame drawn's scene frame to clip space. Meaningful only while a frame has been drawn.
     */
    public Matrix4fc getFrameSceneToClip() {
        return this.frameSceneToClip;
    }

    /**
     * The projected y-coordinate of a scene point in GUI pixels down from the screen's top edge, without clamping
     * or allocation.
     * Meaningful only while a frame has been drawn and the window dimensions and GUI scale still match that frame.
     *
     * @param scenePoint a point in scene coordinates with a nonzero clip-space w
     */
    public float guiYOf(@Nonnull Vector3fc scenePoint) {
        this.projectedPoint.set(scenePoint, 1.0F).mul(this.frameSceneToClip);
        float ndcY = this.projectedPoint.y / this.projectedPoint.w;
        Window window = Minecraft.getInstance().getWindow();
        // Unrounded GUI height keeps the projected point aligned with the scene at every window size
        double guiHeight = window.getHeight() / window.getGuiScale();
        return (float) ((1.0 - ndcY) / 2.0 * guiHeight);
    }

    /**
     * The window's cursor in normalized device coordinates, -1 at the left edge to 1 at the right. It reads the
     * window's cursor rather than the screen's GUI-scaled one, which rounds to whole GUI px.
     */
    public float getCursorNdcX() {
        Minecraft minecraft = Minecraft.getInstance();
        return (float) (2.0 * minecraft.mouseHandler.xpos() / minecraft.getWindow().getScreenWidth() - 1.0);
    }

    /**
     * The window's cursor in normalized device coordinates, -1 at the bottom edge to 1 at the top.
     */
    public float getCursorNdcY() {
        Minecraft minecraft = Minecraft.getInstance();
        return (float) (1.0 - 2.0 * minecraft.mouseHandler.ypos() / minecraft.getWindow().getScreenHeight());
    }

}
