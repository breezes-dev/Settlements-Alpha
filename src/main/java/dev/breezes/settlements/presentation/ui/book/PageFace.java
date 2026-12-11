package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.scene.PageSurface;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.GuiGraphics;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A page's surface and the page last drawn into it. A page is drawn into it again only when the surface is rebuilt,
 * another page takes its place, or the page asks to be redrawn.
 */
@ClientSide
final class PageFace {

    private final PageSurface surface = new PageSurface(BookPage.WIDTH, BookPage.HEIGHT);

    @Nullable
    private BookPage drawnPage;

    /**
     * Draws the page if its texture needs updating at the requested density. Drawing leaves the main target bound
     * for writing with its viewport.
     *
     * @param enclosing         the GUI pass's graphics, whose pending drawing is flushed before drawing the page
     * @param texelsPerGuiPixel the positive number of texels per GUI pixel
     */
    void ensureDrawn(@Nonnull GuiGraphics enclosing, @Nonnull BookPage page, int texelsPerGuiPixel) {
        boolean surfaceRebuilt = this.surface.ensureBuiltForTexelsPerGuiPixel(texelsPerGuiPixel);
        if (!surfaceRebuilt && page == this.drawnPage && !page.needsRedraw()) {
            return;
        }

        PageCanvas.drawInto(enclosing, this.surface.getTarget(), BookPage.WIDTH, BookPage.HEIGHT, page::draw);
        this.surface.regenerateMipmaps();
        this.drawnPage = page;
    }

    /**
     * Builds the surface if missing or built at a different density. A rebuild discards the cached drawing and leaves
     * the main target bound for writing with its viewport. Drawing into the built surface needs no texture allocation.
     *
     * @param texelsPerGuiPixel the positive number of texels per GUI pixel
     */
    void ensureBuilt(int texelsPerGuiPixel) {
        if (this.surface.ensureBuiltForTexelsPerGuiPixel(texelsPerGuiPixel)) {
            this.drawnPage = null;
        }
    }

    /**
     * Whether the page is the one last drawn into the surface.
     */
    boolean holds(@Nonnull BookPage page) {
        return page == this.drawnPage;
    }

    /**
     * The surface's color texture, sampled through its mip chain.
     *
     * @throws IllegalStateException if the surface is not built
     */
    int getTextureId() {
        return this.surface.getTarget().getColorTextureId();
    }

    /**
     * Frees the surface, if built, and forgets the page drawn into it.
     */
    void release() {
        this.surface.release();
        this.drawnPage = null;
    }

}
