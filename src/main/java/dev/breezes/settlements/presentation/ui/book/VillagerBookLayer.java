package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.breezes.settlements.di.ClientScope;
import dev.breezes.settlements.presentation.ui.ClientSurfaceSuppression;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.presentation.ui.scene.SceneCamera;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * The GUI layer that draws the villager book and its backdrop while the book is visible, above every other layer and
 * beneath the book's own screen. It keeps drawing the book's close-out after that screen has closed.
 * <p>
 * Frames that reuse cached surfaces and meshes allocate nothing in this mod's code unless they start an automatic
 * page turn.
 */
@ClientSide
@ClientScope
@RequiredArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerBookLayer implements LayeredDraw.Layer {

    private static final ResourceLocation INWORLD_MENU_BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/inworld_menu_background.png");

    /**
     * Both sides of the gutter, held once: values copies its array on every call.
     */
    private static final PageSide[] PAGE_SIDES = PageSide.values();

    private final VillagerBookClientState bookState;

    /**
     * The book's frame to eye space this frame.
     */
    private final Matrix4f bookToEye = new Matrix4f();

    /**
     * Reusable transform from the extended ribbon's surface to the book.
     */
    private final Matrix4f extendedRibbonToBook = new Matrix4f();

    /**
     * Reusable transform from arrow-local GUI pixels to the posed book frame.
     */
    private final Matrix4f arrowToBook = new Matrix4f();

    @Override
    public void render(@Nonnull GuiGraphics guiGraphics, @Nonnull DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        // Using unrounded dimensions keeps the sizing thresholds aligned with the GUI projection
        float canvasWidth = (float) (window.getWidth() / window.getGuiScale());
        float canvasHeight = (float) (window.getHeight() / window.getGuiScale());
        if (!this.bookState.advanceToPresent(canvasWidth, canvasHeight, minecraft.screen != null)
                || ClientSurfaceSuppression.isVillagerBookSuppressed(minecraft)) {
            return;
        }

        int texelsPerGuiPixel = BookScale.texelsPerGuiPixel(window.getGuiScale(),
                this.bookState.getBookScale());
        for (PageSide side : PAGE_SIDES) {
            PageFace face = this.bookState.getRestingPageFace(side);
            face.ensureDrawn(guiGraphics, this.bookState.getRestingPage(side), texelsPerGuiPixel);
        }
        // Keep spare faces ready so a turn at the same density can start without allocating textures
        List<PageFace> pageFaces = this.bookState.getPageFaces();
        for (int faceIndex = 0; faceIndex < pageFaces.size(); faceIndex++) {
            pageFaces.get(faceIndex).ensureBuilt(texelsPerGuiPixel);
        }
        int turningPageCount = this.bookState.getTurningPageCount();
        for (int turningPageIndex = 0; turningPageIndex < turningPageCount; turningPageIndex++) {
            this.bookState.getTurningPageFace(turningPageIndex).ensureDrawn(guiGraphics,
                    this.bookState.getTurningPage(turningPageIndex), texelsPerGuiPixel);
        }
        // Keep the scribbles ready so a riffle at the same density can start without repainting them
        List<PageFace> riffleSheetFaces = this.bookState.getRiffleSheetFaces();
        List<BookPage> riffleSheets = this.bookState.getRiffleSheets();
        for (int sheetIndex = 0; sheetIndex < riffleSheetFaces.size(); sheetIndex++) {
            riffleSheetFaces.get(sheetIndex).ensureDrawn(guiGraphics, riffleSheets.get(sheetIndex),
                    texelsPerGuiPixel);
        }
        CoverPlate coverPlate = this.bookState.getCoverPlate();
        coverPlate.ensureDrawn(guiGraphics, this.bookState.getVillagerName(), minecraft.font, texelsPerGuiPixel);
        List<RibbonLayout.Placement> ribbonPlacements = this.bookState.getRibbonPlacements();
        List<ChapterRibbon> ribbons = this.bookState.getRibbons();
        // Cache both colors so a riffle can switch the current ribbon without repainting at the same density
        for (int chapterIndex = 0; chapterIndex < ribbons.size(); chapterIndex++) {
            ribbons.get(chapterIndex).ensureDrawn(guiGraphics, texelsPerGuiPixel);
        }
        // Cache every sprite so a turn, a hover, or a change of availability at the same density needs no repaint
        PageTurnArrowSurfaces arrowSurfaces = this.bookState.getPageTurnArrowSurfaces();
        arrowSurfaces.ensureDrawn(guiGraphics, texelsPerGuiPixel);
        BookPose pose = this.bookState.getPose();
        BookMeshes meshes = this.bookState.getMeshes();
        meshes.ensureBuilt(this.bookState.getBinding(), pose, this.bookState.getLeftBlockDepth());

        drawBackdrop(guiGraphics, pose.getPresence());

        SceneCamera sceneCamera = this.bookState.getSceneCamera();
        sceneCamera.beginFrame(guiGraphics);
        Matrix4fc bookToScene = this.bookState.getBookToScene();
        this.bookToEye.set(RenderSystem.getModelViewMatrix()).mul(bookToScene);
        // The book's faces are wound to face outward, and unculled, faces lying back to back, as the shut book's pages
        // do, would fight for depth
        RenderSystem.enableCull();
        meshes.drawBinding(this.bookToEye, bookToScene);
        meshes.drawPaper(this.bookToEye, bookToScene);
        // Desaturating at draw time lets unavailable pages reuse their cached textures
        boolean pagesDesaturated = this.bookState.getPageState().isUnavailable();
        for (PageSide side : PAGE_SIDES) {
            meshes.drawRestingPage(this.bookState.getRestingPageFace(side).getTextureId(),
                    this.bookState.getRestingPageToBook(side), this.bookToEye, pagesDesaturated);
        }
        // Each face is drawn only from its front, so the face turned toward the reader shows
        for (int turningPageIndex = 0; turningPageIndex < turningPageCount; turningPageIndex++) {
            meshes.drawTurningPage(this.bookState.getTurningPageFace(turningPageIndex).getTextureId(),
                    this.bookState.getTurningPageToBook(turningPageIndex),
                    this.bookState.getRestingPageToBook(this.bookState.getTurningPageSide(turningPageIndex)),
                    this.bookToEye, bookToScene, pagesDesaturated);
        }
        // The cut-outs last, since each blends over the opaque binding, paper, and sheets it lies on
        meshes.drawCutOut(coverPlate.getTextureId(), this.bookState.getCoverPlateToBook(), CoverPlate.WIDTH,
                CoverPlate.HEIGHT, this.bookToEye, bookToScene);
        // Use the carrying face's transform and light to keep each arrow aligned with its page through a turn
        for (PageSide side : PAGE_SIDES) {
            PageTurnArrow arrow = this.bookState.getRestingPageArrow(side);
            if (arrow != null) {
                arrow.placeOnPage(this.bookState.getRestingPageToBook(side), this.arrowToBook);
                int textureId = arrowSurfaces.getTextureId(arrow, this.bookState.isRestingPageArrowDisabled(side),
                        this.bookState.isArrowHovered(arrow));
                meshes.drawCutOutOnRestingPage(textureId, this.arrowToBook, PageTurnArrow.WIDTH, PageTurnArrow.HEIGHT,
                        this.bookToEye);
            }
        }
        for (int turningPageIndex = 0; turningPageIndex < turningPageCount; turningPageIndex++) {
            PageTurnArrow arrow = this.bookState.getTurningPageArrow(turningPageIndex);
            if (arrow != null) {
                arrow.placeOnPage(this.bookState.getTurningPageToBook(turningPageIndex), this.arrowToBook);
                // Targets exist only at rest, so a turning arrow is never under the cursor
                int textureId = arrowSurfaces.getTextureId(arrow,
                        this.bookState.isTurningPageArrowDisabled(turningPageIndex), false);
                meshes.drawCutOutOnTurningPage(textureId, this.arrowToBook, PageTurnArrow.WIDTH, PageTurnArrow.HEIGHT,
                        this.bookState.getRestingPageToBook(this.bookState.getTurningPageSide(turningPageIndex)),
                        this.bookToEye, bookToScene);
            }
        }
        for (int chapterIndex = 0; chapterIndex < ribbonPlacements.size(); chapterIndex++) {
            RibbonLayout.Placement placement = ribbonPlacements.get(chapterIndex);
            PaperBlockSurface surface = placement.getSurface();
            Matrix4fc ribbonToBook = this.bookState.getRibbonToBook(chapterIndex);
            float extension = this.bookState.getRibbonExtension(chapterIndex);
            // The current ribbon already rests at full length, so only a linen ribbon slides out
            if (extension > 0.0F && !placement.isCurrent()) {
                // Use local x to extend toward the fore-edge at the book's current angle
                ribbonToBook = this.extendedRibbonToBook.set(ribbonToBook)
                        .translate(RibbonLayout.TUCK * extension, 0.0F, 0.0F);
            }
            meshes.drawCutOut(ribbons.get(chapterIndex).getTextureId(placement.isCurrent()), ribbonToBook,
                    surface.getWidth(), surface.getHeight(), this.bookToEye, bookToScene);
        }
        sceneCamera.endFrame();
    }

    /**
     * Darkens the world and HUD behind the book with vanilla's in-world menu background, tiled across the screen with
     * its alpha scaled by the presence. Draws nothing at zero presence; otherwise leaves depth testing and blending
     * off and the shader color white.
     *
     * @param presence from 0, which leaves the main target as it is, to 1, which darkens as vanilla's screens do
     */
    private static void drawBackdrop(@Nonnull GuiGraphics guiGraphics, float presence) {
        if (presence <= 0.0F) {
            return;
        }

        // Pending drawing flushed after the darken would land on top of it
        guiGraphics.flush();
        // A full-screen quad drawn with depth testing leaves depth that hides what is drawn after it
        RenderSystem.disableDepthTest();

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, presence);
        // Vanilla's helper turns blending on without choosing a function, so whatever drew last would choose it
        RenderSystem.defaultBlendFunc();
        Screen.renderMenuBackgroundTexture(guiGraphics, INWORLD_MENU_BACKGROUND, 0, 0, 0.0F, 0.0F,
                guiGraphics.guiWidth(), guiGraphics.guiHeight());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

}
