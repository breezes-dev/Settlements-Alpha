package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.scene.PageSurface;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * A cache of page-turn arrow sprites in surfaces with premultiplied color. Switching between sprites requires no
 * repaint while the surfaces are built at the current texel density.
 */
@ClientSide
final class PageTurnArrowSurfaces {

    // Cached because values() copies its array on each call
    private static final PageTurnArrow[] ARROWS = PageTurnArrow.values();

    /**
     * Each arrow's resting sprite, by the arrow's ordinal.
     */
    private final PageSurface[] restingSurfaces = newSurfaces();

    /**
     * Each arrow's highlighted sprite, by the arrow's ordinal.
     */
    private final PageSurface[] highlightedSurfaces = newSurfaces();

    /**
     * Each arrow's disabled sprite, by the arrow's ordinal.
     */
    private final PageSurface[] disabledSurfaces = newSurfaces();

    /**
     * Paints the arrow sprites if their surfaces are missing or built for a different texel density. After a rebuild,
     * leaves the main target and its viewport bound for drawing.
     *
     * @param enclosing         the GUI pass's graphics, whose pending drawing is flushed before painting
     * @param texelsPerGuiPixel the positive number of texels per GUI pixel
     */
    void ensureDrawn(@Nonnull GuiGraphics enclosing, int texelsPerGuiPixel) {
        for (PageTurnArrow arrow : ARROWS) {
            ensureSpriteDrawn(enclosing, this.restingSurfaces[arrow.ordinal()], arrow.getRestingSprite(),
                    texelsPerGuiPixel);
            ensureSpriteDrawn(enclosing, this.highlightedSurfaces[arrow.ordinal()], arrow.getHighlightedSprite(),
                    texelsPerGuiPixel);
            ensureSpriteDrawn(enclosing, this.disabledSurfaces[arrow.ordinal()], arrow.getDisabledSprite(),
                    texelsPerGuiPixel);
        }
    }

    /**
     * The mipmapped color texture of the arrow's sprite. A disabled arrow has no highlight, which would invite a click
     * it refuses.
     *
     * @param disabled    whether to select the sprite of an arrow whose spread cannot be opened
     * @param highlighted whether to select the sprite shown under the cursor; ignored for a disabled arrow
     * @throws IllegalStateException if that surface is not built
     */
    int getTextureId(@Nonnull PageTurnArrow arrow, boolean disabled, boolean highlighted) {
        PageSurface[] surfaces = this.restingSurfaces;
        if (disabled) {
            surfaces = this.disabledSurfaces;
        } else if (highlighted) {
            surfaces = this.highlightedSurfaces;
        }
        return surfaces[arrow.ordinal()].getTarget().getColorTextureId();
    }

    /**
     * Frees every surface that is built.
     */
    void release() {
        for (int arrowIndex = 0; arrowIndex < ARROWS.length; arrowIndex++) {
            this.restingSurfaces[arrowIndex].release();
            this.highlightedSurfaces[arrowIndex].release();
            this.disabledSurfaces[arrowIndex].release();
        }
    }

    private static void ensureSpriteDrawn(@Nonnull GuiGraphics enclosing,
                                          @Nonnull PageSurface surface,
                                          @Nonnull ResourceLocation sprite,
                                          int texelsPerGuiPixel) {
        if (!surface.ensureBuiltForTexelsPerGuiPixel(texelsPerGuiPixel)) {
            return;
        }

        // Blended over the cleared surface, the sprite's color lands multiplied by its own alpha
        PageCanvas.drawInto(enclosing, surface.getTarget(), PageTurnArrow.WIDTH, PageTurnArrow.HEIGHT,
                canvas -> canvas.blitSprite(sprite, 0, 0, PageTurnArrow.WIDTH, PageTurnArrow.HEIGHT));
        surface.regenerateMipmaps();
    }

    private static PageSurface[] newSurfaces() {
        PageSurface[] surfaces = new PageSurface[ARROWS.length];
        for (int arrowIndex = 0; arrowIndex < ARROWS.length; arrowIndex++) {
            surfaces[arrowIndex] = new PageSurface(PageTurnArrow.WIDTH, PageTurnArrow.HEIGHT);
        }
        return surfaces;
    }

}
