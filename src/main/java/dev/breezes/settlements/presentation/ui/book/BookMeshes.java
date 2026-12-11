package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Owns and draws the book's GPU meshes. Build, draw, and release them on the render thread.
 * <p>
 * Draws require back-face culling and leave the shader color white. Book-to-scene transforms may rotate, translate,
 * and scale uniformly. Where required, the book-to-eye transform must match. Textured draws use the surface-local
 * coordinates defined by {@link BookFrames}.
 */
@ClientSide
final class BookMeshes {

    /**
     * The light's direction in view space, normalized.
     */
    private static final Vector3fc LIGHT_DIRECTION = new Vector3f(-0.35F, 0.6F, 1.0F).normalize();
    /**
     * Light level on a surface facing away from the key light.
     */
    private static final float AMBIENT_LIGHT = 0.6F;

    /**
     * The direction toward the reader in scene space and the outward normal in surface-local coordinates.
     */
    private static final Vector3fc Z_AXIS = new Vector3f(0.0F, 0.0F, 1.0F);

    private static final Vector3fc EVEN_LAYER_EDGE_COLOR = new Vector3f(0.925F, 0.835F, 0.620F);
    private static final Vector3fc ODD_LAYER_EDGE_COLOR = new Vector3f(0.835F, 0.725F, 0.505F);

    // Cache the enum arrays because values() copies its array on each call.
    private static final PageSide[] PAGE_SIDES = PageSide.values();
    private static final PaperBlock.Facing[] PAPER_FACINGS = PaperBlock.Facing.values();

    private static final int PAPER_GROUP_COUNT = PAGE_SIDES.length * PAPER_FACINGS.length;

    private static final int QUAD_CORNERS = 4;

    private final RenderType bindingRenderType = RenderType.entityCutout(VillagerBookBindingModel.TEXTURE);

    @Nullable
    private VertexBuffer bindingBuffer;

    /**
     * The shared unit quad for textured draws. Null while unallocated.
     */
    @Nullable
    private VertexBuffer surfaceQuadBuffer;

    /**
     * One buffer per block and facing so each draw can use one shade for faces with a common outward normal.
     * Entries are null while unallocated.
     */
    private final VertexBuffer[] paperGroupBuffers = new VertexBuffer[PAPER_GROUP_COUNT];

    /**
     * Whether each group's latest build produced faces. An empty group can still have geometry from an earlier upload.
     */
    private final boolean[] paperGroupHasFaces = new boolean[PAPER_GROUP_COUNT];

    /**
     * Each paper group's outward normal in the book's frame, as last built.
     */
    private final Vector3f[] paperGroupNormalsInBook = newVectors(PAPER_GROUP_COUNT);

    // NaN compares unequal to every openness value, forcing a build for newly allocated buffers.
    private float bindingBuiltForOpenness = Float.NaN;
    private float bindingBuiltForClaspUndone = Float.NaN;
    private float paperBuiltForOpenness = Float.NaN;
    private int paperBuiltForLeftBlockDepth;

    // Scratch state for the reusable face visitor while one paper group is being built.
    private final Matrix4f paperBlockToBook = new Matrix4f();
    @Nullable
    private BufferBuilder paperGroupBuilder;
    private PaperBlock.Facing paperGroupFacing = PaperBlock.Facing.TOP;
    private Vector3fc paperGroupNormalInBook = Z_AXIS;
    private final Vector3f[] paperFaceCorners = newVectors(QUAD_CORNERS);
    private final Vector3f windingFirstEdge = new Vector3f();
    private final Vector3f windingSecondEdge = new Vector3f();
    private final PaperBlock.FaceVisitor paperFaceAdder = this::addPaperFaceToGroup;

    private final Matrix4f surfaceToEye = new Matrix4f();
    private final Vector3f surfaceNormalInScene = new Vector3f();
    private final Vector3f restingPageNormalInScene = new Vector3f();
    private final Vector3f lightInBook = new Vector3f();
    private final Vector3f readerInBook = new Vector3f();

    /**
     * Builds the meshes for the supplied binding, pose, and paper split. Caches the book-space meshes across changes
     * to scene and overlay placement.
     *
     * @param binding        the binding for this mesh cache. Release the meshes before supplying a different binding.
     * @param leftBlockDepth the thickness of the left paper block in GUI pixels
     * @throws IllegalArgumentException if the paper split leaves either block without a layer
     */
    void ensureBuilt(@Nonnull VillagerBookBindingModel binding, @Nonnull BookPose pose, int leftBlockDepth) {
        if (this.surfaceQuadBuffer == null) {
            this.allocate();
        }

        float openness = pose.getOpenness();
        float claspUndone = pose.getClaspUndone();
        if (openness != this.bindingBuiltForOpenness || claspUndone != this.bindingBuiltForClaspUndone) {
            BufferBuilder bindingBuilder = Tesselator.getInstance()
                    .begin(this.bindingRenderType.mode(), this.bindingRenderType.format());
            binding.bakeAt(pose, bindingBuilder);
            upload(this.bindingBuffer, bindingBuilder.buildOrThrow());
            this.bindingBuiltForOpenness = openness;
            this.bindingBuiltForClaspUndone = claspUndone;
        }

        if (openness != this.paperBuiltForOpenness || leftBlockDepth != this.paperBuiltForLeftBlockDepth) {
            this.buildPaper(binding.getGeometry(), pose, leftBlockDepth);
            this.paperBuiltForOpenness = openness;
            this.paperBuiltForLeftBlockDepth = leftBlockDepth;
        }
    }

    /**
     * Draws the binding with the book's lighting. Enter with white shader color. Sets vanilla's GUI item lighting
     * afterward and leaves depth testing and blending disabled.
     *
     * @throws IllegalStateException if the meshes are not built
     */
    void drawBinding(@Nonnull Matrix4f bookToEye, @Nonnull Matrix4fc bookToScene) {
        if (this.bindingBuffer == null) {
            throw new IllegalStateException("The book's meshes are not built");
        }

        // Transposing reverses the rotation, and normalization removes the uniform scale from the light directions
        // A fill light from the reader's direction lights faces turned away from the key light
        this.lightInBook.set(LIGHT_DIRECTION).mulTransposeDirection(bookToScene).normalize();
        this.readerInBook.set(Z_AXIS).mulTransposeDirection(bookToScene).normalize();

        this.bindingRenderType.setupRenderState();
        RenderSystem.setShaderLights(this.lightInBook, this.readerInBook);
        draw(this.bindingBuffer, bookToEye, RenderSystem.getShader());
        this.bindingRenderType.clearRenderState();
        Lighting.setupFor3DItems();
    }

    /**
     * Draws both paper blocks, shading each face based on its orientation in the scene.
     * Leaves depth testing enabled and blending disabled.
     *
     * @throws IllegalStateException if the meshes are not built
     */
    void drawPaper(@Nonnull Matrix4f bookToEye, @Nonnull Matrix4fc bookToScene) {
        if (this.surfaceQuadBuffer == null) {
            throw new IllegalStateException("The book's meshes are not built");
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float restingPageLight = this.restingPageLight(bookToScene);
        for (int group = 0; group < PAPER_GROUP_COUNT; group++) {
            if (!this.paperGroupHasFaces[group]) {
                continue;
            }

            bookToScene.transformDirection(this.paperGroupNormalsInBook[group], this.surfaceNormalInScene).normalize();
            float shade = shadeOf(this.surfaceNormalInScene, restingPageLight);
            RenderSystem.setShaderColor(shade, shade, shade, 1.0F);
            draw(this.paperGroupBuffers[group], bookToEye, RenderSystem.getShader());
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Draws a resting page without directional shading.
     * <p>
     * Requires white shader color. Leaves depth testing enabled and blending disabled.
     *
     * @param textureId   the page's color texture ID
     * @param pageToBook  the transform from page-local GUI pixels to the posed book frame
     * @param bookToEye   the transform from the posed book frame to eye space
     * @param desaturated whether to reduce the page colors' saturation and brightness
     * @throws IllegalStateException if the meshes are unbuilt or desaturation is requested before the shader is loaded
     */
    void drawRestingPage(int textureId,
                         @Nonnull Matrix4fc pageToBook,
                         @Nonnull Matrix4fc bookToEye,
                         boolean desaturated) {
        if (this.surfaceQuadBuffer == null) {
            throw new IllegalStateException("The book's meshes are not built");
        }

        this.surfaceToEye.set(bookToEye).mul(pageToBook).scale(BookPage.WIDTH, BookPage.HEIGHT, 1.0F);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.setShader(desaturated
                ? DesaturatedBookPageShader::getShader
                : GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, textureId);

        // Keep page colors independent of the pose to preserve reading contrast.
        draw(this.surfaceQuadBuffer, this.surfaceToEye, RenderSystem.getShader());
    }

    /**
     * Draws a page on one face of a turning sheet. Directional shading can darken the page colors and leaves them
     * unchanged at the corresponding resting page's orientation, so a sheet leaves and lands without a step in
     * brightness.
     * <p>
     * Leaves depth testing enabled, blending disabled, and the shader color white.
     *
     * @param textureId         the face's color texture ID
     * @param pageToBook        the transform from face-local GUI pixels to the posed book frame
     * @param restingPageToBook the transform from the corresponding resting page's GUI pixels to the posed book frame
     * @param bookToEye         the transform from the posed book frame to eye space
     * @param bookToScene       the transform from the posed book frame to scene space, matching bookToEye
     * @param desaturated       whether to reduce the page colors' saturation and brightness
     * @throws IllegalStateException if the meshes are unbuilt or desaturation is requested before the shader is loaded
     */
    void drawTurningPage(int textureId,
                         @Nonnull Matrix4fc pageToBook,
                         @Nonnull Matrix4fc restingPageToBook,
                         @Nonnull Matrix4fc bookToEye,
                         @Nonnull Matrix4fc bookToScene,
                         boolean desaturated) {
        if (this.surfaceQuadBuffer == null) {
            throw new IllegalStateException("The book's meshes are not built");
        }

        this.surfaceToEye.set(bookToEye).mul(pageToBook).scale(BookPage.WIDTH, BookPage.HEIGHT, 1.0F);
        float shade = this.turningPageShade(pageToBook, restingPageToBook, bookToScene);

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.setShader(desaturated
                ? DesaturatedBookPageShader::getShader
                : GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, textureId);
        RenderSystem.setShaderColor(shade, shade, shade, 1.0F);
        draw(this.surfaceQuadBuffer, this.surfaceToEye, RenderSystem.getShader());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Composites a textured overlay over the scene, shading it based on its orientation.
     * <p>
     * Leaves depth testing enabled and blending disabled, with the default blend function.
     *
     * @param textureId the overlay's color texture ID, with premultiplied alpha
     * @param width     the overlay's width in GUI pixels
     * @param height    the overlay's height in GUI pixels
     * @throws IllegalStateException if the meshes are not built
     */
    void drawCutOut(int textureId,
                    @Nonnull Matrix4fc surfaceToBook,
                    int width,
                    int height,
                    @Nonnull Matrix4fc bookToEye,
                    @Nonnull Matrix4fc bookToScene) {
        float restingPageLight = this.restingPageLight(bookToScene);
        surfaceToBook.transformDirection(Z_AXIS, this.surfaceNormalInScene);
        bookToScene.transformDirection(this.surfaceNormalInScene).normalize();
        float shade = shadeOf(this.surfaceNormalInScene, restingPageLight);
        this.drawPremultipliedOverlay(textureId, surfaceToBook, width, height, bookToEye, shade);
    }

    /**
     * Composites a textured overlay on a resting page without directional shading.
     * <p>
     * Leaves depth testing enabled and blending disabled, with the default blend function.
     *
     * @param textureId     the overlay's color texture ID, with premultiplied alpha
     * @param surfaceToBook the transform from overlay-local GUI pixels to the posed book frame
     * @param width         the overlay's width in GUI pixels
     * @param height        the overlay's height in GUI pixels
     * @param bookToEye     the transform from the posed book frame to eye space
     * @throws IllegalStateException if the meshes are not built
     */
    void drawCutOutOnRestingPage(int textureId,
                                 @Nonnull Matrix4fc surfaceToBook,
                                 int width,
                                 int height,
                                 @Nonnull Matrix4fc bookToEye) {
        this.drawPremultipliedOverlay(textureId, surfaceToBook, width, height, bookToEye, 1.0F);
    }

    /**
     * Composites a textured overlay on a turning sheet with the same directional shading as that face.
     * <p>
     * Leaves depth testing enabled and blending disabled, with the default blend function.
     *
     * @param textureId         the overlay's color texture ID, with premultiplied alpha
     * @param surfaceToBook     the transform from overlay-local GUI pixels to the posed book frame, its z axis along
     *                          the face's outward normal
     * @param width             the overlay's width in GUI pixels
     * @param height            the overlay's height in GUI pixels
     * @param restingPageToBook the transform from the corresponding resting page's GUI pixels to the posed book frame
     * @param bookToEye         the transform from the posed book frame to eye space
     * @param bookToScene       the transform from the posed book frame to scene space, matching bookToEye
     * @throws IllegalStateException if the meshes are not built
     */
    void drawCutOutOnTurningPage(int textureId,
                                 @Nonnull Matrix4fc surfaceToBook,
                                 int width,
                                 int height,
                                 @Nonnull Matrix4fc restingPageToBook,
                                 @Nonnull Matrix4fc bookToEye,
                                 @Nonnull Matrix4fc bookToScene) {
        float shade = this.turningPageShade(surfaceToBook, restingPageToBook, bookToScene);
        this.drawPremultipliedOverlay(textureId, surfaceToBook, width, height, bookToEye, shade);
    }

    /**
     * Frees any allocated buffers so the next build starts with fresh meshes. Safe to call again after release.
     */
    void release() {
        closeIfAllocated(this.bindingBuffer);
        closeIfAllocated(this.surfaceQuadBuffer);
        this.bindingBuffer = null;
        this.surfaceQuadBuffer = null;
        for (int group = 0; group < PAPER_GROUP_COUNT; group++) {
            closeIfAllocated(this.paperGroupBuffers[group]);
            this.paperGroupBuffers[group] = null;
            this.paperGroupHasFaces[group] = false;
        }
        this.bindingBuiltForOpenness = Float.NaN;
        this.bindingBuiltForClaspUndone = Float.NaN;
        this.paperBuiltForOpenness = Float.NaN;
    }

    private void allocate() {
        // Binding and paper geometry can change on successive animation frames.
        this.bindingBuffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        for (int group = 0; group < PAPER_GROUP_COUNT; group++) {
            this.paperGroupBuffers[group] = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        }

        this.surfaceQuadBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder quadBuilder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        // The surface transform reverses handedness. Wind toward local -z so culling keeps the outward face.
        // Render target textures put their bottom row at v = 0, which is the quad's bottom edge.
        quadBuilder.addVertex(0.0F, 1.0F, 0.0F).setUv(0.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        quadBuilder.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        quadBuilder.addVertex(1.0F, 0.0F, 0.0F).setUv(1.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        quadBuilder.addVertex(0.0F, 0.0F, 0.0F).setUv(0.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        upload(this.surfaceQuadBuffer, quadBuilder.buildOrThrow());
    }

    private void buildPaper(@Nonnull BookBindingGeometry geometry, @Nonnull BookPose pose, int leftBlockDepth) {
        for (int sideIndex = 0; sideIndex < PAGE_SIDES.length; sideIndex++) {
            PageSide side = PAGE_SIDES[sideIndex];
            int blockDepth = side == PageSide.LEFT ? leftBlockDepth : BookFrames.PAPER_DEPTH - leftBlockDepth;
            BookFrames.blockToBook(geometry, pose, side, this.paperBlockToBook);
            for (int facingIndex = 0; facingIndex < PAPER_FACINGS.length; facingIndex++) {
                int group = sideIndex * PAPER_FACINGS.length + facingIndex;
                this.paperGroupFacing = PAPER_FACINGS[facingIndex];
                Vector3f normalInBook = this.paperGroupNormalsInBook[group];
                this.paperGroupNormalInBook = this.paperBlockToBook
                        .transformDirection(this.paperGroupFacing.getOutwardNormal(), normalInBook)
                        .normalize();
                this.paperGroupBuilder = Tesselator.getInstance()
                        .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                PaperBlock.visitVisibleFaces(blockDepth, pose.getOpenness(), this.paperFaceAdder);
                MeshData mesh = this.paperGroupBuilder.build();
                this.paperGroupBuilder = null;
                this.paperGroupHasFaces[group] = mesh != null;
                if (mesh != null) {
                    // Release this group's mesh data on upload so the tessellator can reuse its storage.
                    upload(this.paperGroupBuffers[group], mesh);
                }
            }
        }
    }

    private void addPaperFaceToGroup(int layer,
                                     @Nonnull PaperBlock.Facing facing,
                                     float minX,
                                     float maxX,
                                     float minY,
                                     float maxY,
                                     float minZ,
                                     float maxZ) {
        BufferBuilder builder = this.paperGroupBuilder;
        if (facing != this.paperGroupFacing || builder == null) {
            return;
        }

        // Select the corners of the face's plane in perimeter order in block coordinates.
        Vector3f[] corners = this.paperFaceCorners;
        switch (facing) {
            case FORE_EDGE -> {
                corners[0].set(minX, minY, minZ);
                corners[1].set(minX, maxY, minZ);
                corners[2].set(minX, maxY, maxZ);
                corners[3].set(minX, minY, maxZ);
            }
            case HEAD, TAIL -> {
                corners[0].set(minX, minY, minZ);
                corners[1].set(maxX, minY, minZ);
                corners[2].set(maxX, minY, maxZ);
                corners[3].set(minX, minY, maxZ);
            }
            case TOP -> {
                corners[0].set(minX, minY, minZ);
                corners[1].set(maxX, minY, minZ);
                corners[2].set(maxX, maxY, minZ);
                corners[3].set(minX, maxY, minZ);
            }
        }
        for (Vector3f corner : corners) {
            this.paperBlockToBook.transformPosition(corner);
        }

        // Check winding in book coordinates so culling keeps outward faces after the left block's reflection.
        this.windingFirstEdge.set(corners[1]).sub(corners[0])
                .cross(this.windingSecondEdge.set(corners[2]).sub(corners[0]));
        boolean counterclockwise = this.windingFirstEdge.dot(this.paperGroupNormalInBook) > 0.0F;

        Vector3fc edgeColor = layer % 2 == 0 ? EVEN_LAYER_EDGE_COLOR : ODD_LAYER_EDGE_COLOR;
        for (int index = 0; index < QUAD_CORNERS; index++) {
            Vector3f corner = corners[counterclockwise ? index : QUAD_CORNERS - 1 - index];
            builder.addVertex(corner.x, corner.y, corner.z)
                    .setColor(edgeColor.x(), edgeColor.y(), edgeColor.z(), 1.0F);
        }
    }

    /**
     * Composites a premultiplied overlay with its color scaled by the shade. Leaves depth testing enabled and blending
     * disabled, with the default blend function and white shader color.
     *
     * @throws IllegalStateException if the meshes are not built
     */
    private void drawPremultipliedOverlay(int textureId,
                                          @Nonnull Matrix4fc surfaceToBook,
                                          int width,
                                          int height,
                                          @Nonnull Matrix4fc bookToEye,
                                          float shade) {
        if (this.surfaceQuadBuffer == null) {
            throw new IllegalStateException("The book's meshes are not built");
        }

        this.surfaceToEye.set(bookToEye).mul(surfaceToBook).scale(width, height, 1.0F);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();

        // Shade only the premultiplied RGB so lighting preserves coverage
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, textureId);
        RenderSystem.setShaderColor(shade, shade, shade, 1.0F);
        draw(this.surfaceQuadBuffer, this.surfaceToEye, RenderSystem.getShader());

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * The shade of a turning surface, equal to one at the corresponding resting page's orientation.
     *
     * @param surfaceToBook     the surface's transform to the posed book frame, with z along the face's outward normal
     * @param restingPageToBook the corresponding resting page's frame in the posed book frame
     * @param bookToScene       the transform from the posed book frame to scene space
     */
    private float turningPageShade(@Nonnull Matrix4fc surfaceToBook,
                                   @Nonnull Matrix4fc restingPageToBook,
                                   @Nonnull Matrix4fc bookToScene) {
        surfaceToBook.transformDirection(Z_AXIS, this.surfaceNormalInScene);
        bookToScene.transformDirection(this.surfaceNormalInScene).normalize();
        restingPageToBook.transformDirection(Z_AXIS, this.restingPageNormalInScene);
        bookToScene.transformDirection(this.restingPageNormalInScene).normalize();
        // Use the matching page normal because a flat normal would darken a sheet as it lands on the left block
        return shadeOf(this.surfaceNormalInScene, lightFalling(this.restingPageNormalInScene));
    }

    /**
     * Returns the reference light level for a flat page pitched and rolled with the whole book.
     */
    private float restingPageLight(@Nonnull Matrix4fc bookToScene) {
        // Use the flat book's normal so turning either cover cannot change the lighting baseline.
        return lightFalling(bookToScene.transformDirection(Z_AXIS, this.restingPageNormalInScene).normalize());
    }

    /**
     * Returns a color multiplier relative to a flat page, capped at 1.
     *
     * @param normal           the surface's outward unit normal in scene space
     * @param restingPageLight the reference light level for the draw
     */
    private static float shadeOf(@Nonnull Vector3fc normal, float restingPageLight) {
        // Preserve the source color on faces that receive at least as much light as the reference page.
        return Math.min(1.0F, lightFalling(normal) / restingPageLight);
    }

    private static float lightFalling(@Nonnull Vector3fc normal) {
        return AMBIENT_LIGHT + (1.0F - AMBIENT_LIGHT) * Math.max(normal.dot(LIGHT_DIRECTION), 0.0F);
    }

    private static Vector3f[] newVectors(int count) {
        Vector3f[] vectors = new Vector3f[count];
        for (int index = 0; index < count; index++) {
            vectors[index] = new Vector3f();
        }
        return vectors;
    }

    private static void closeIfAllocated(@Nullable VertexBuffer buffer) {
        if (buffer != null) {
            buffer.close();
        }
    }

    /**
     * Uploads and closes meshData. Leaves the vertex array unbound on return.
     */
    private static void upload(@Nonnull VertexBuffer buffer, @Nonnull MeshData meshData) {
        buffer.bind();
        buffer.upload(meshData);
        VertexBuffer.unbind();
    }

    private static void draw(@Nonnull VertexBuffer buffer, @Nonnull Matrix4f modelView, @Nonnull ShaderInstance shader) {
        buffer.bind();
        buffer.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), shader);
        VertexBuffer.unbind();
    }

}
