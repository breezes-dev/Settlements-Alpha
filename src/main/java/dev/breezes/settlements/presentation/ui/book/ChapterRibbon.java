package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.scene.PageSurface;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * A chapter ribbon with a fixed glyph and premultiplied color textures. Switching colors reuses the painted textures.
 */
@ClientSide
final class ChapterRibbon {

    // TODO: Add a gray texture when chapters can be unavailable so linen still signals availability
    private static final RibbonColors CURRENT_COLORS = new RibbonColors(0xFFC94A3C, 0xFF9C2A22, 0xFF5E1510, 0xFF2A0F0A);
    private static final RibbonColors OTHER_COLORS = new RibbonColors(0xFFF7EED2, 0xFFE2D2A4, 0xFFB8A57A, 0xFF3A2410);

    /**
     * The current ribbon's shadow: rgb(16, 6, 2) at 35% alpha.
     */
    private static final int SHADOW_COLOR = 0x59100602;
    private static final int GLYPH_SIZE = 8;

    private final ResourceLocation glyphSprite;
    private final int bandLength;
    private final int glyphLeftColumn;
    private final int surfaceWidth;

    /**
     * The red ribbon surface, including its shadow.
     */
    private final PageSurface currentSurface;

    /**
     * The linen surface used when this ribbon is noncurrent.
     */
    private final PageSurface otherSurface;

    /**
     * @param glyphSprite    the chapter's 8 px GUI sprite
     * @param boardForeEdgeX the back board's fore-edge in the right block's frame, which the ribbon's length and its
     *                       glyph's place are measured from
     */
    ChapterRibbon(@Nonnull ResourceLocation glyphSprite, float boardForeEdgeX) {
        this.glyphSprite = glyphSprite;
        this.bandLength = RibbonLayout.bandLength(boardForeEdgeX);
        this.glyphLeftColumn = RibbonLayout.glyphLeftColumn(boardForeEdgeX);
        this.surfaceWidth = RibbonLayout.surfaceWidth(this.bandLength);
        this.currentSurface = new PageSurface(this.surfaceWidth, RibbonLayout.SURFACE_HEIGHT);
        this.otherSurface = new PageSurface(this.surfaceWidth, RibbonLayout.SURFACE_HEIGHT);
    }

    /**
     * Paints both color textures if missing or built at a different density. A rebuild leaves the main target bound
     * for writing with its viewport.
     *
     * @param enclosing         the enclosing GUI graphics, flushed before a rebuild paints the ribbon
     * @param texelsPerGuiPixel the positive number of texels per GUI pixel
     */
    void ensureDrawn(@Nonnull GuiGraphics enclosing, int texelsPerGuiPixel) {
        this.ensureColorDrawn(enclosing, this.currentSurface, true, texelsPerGuiPixel);
        this.ensureColorDrawn(enclosing, this.otherSurface, false, texelsPerGuiPixel);
    }

    /**
     * The mipmapped color texture ID for the selected ribbon color.
     *
     * @param current whether to select the current ribbon texture
     * @throws IllegalStateException if that surface is not built
     */
    int getTextureId(boolean current) {
        PageSurface surface = current ? this.currentSurface : this.otherSurface;
        return surface.getTarget().getColorTextureId();
    }

    /**
     * Frees both surfaces, if built.
     */
    void release() {
        this.currentSurface.release();
        this.otherSurface.release();
    }

    private void ensureColorDrawn(@Nonnull GuiGraphics enclosing,
                                  @Nonnull PageSurface surface,
                                  boolean current,
                                  int texelsPerGuiPixel) {
        if (!surface.ensureBuiltForTexelsPerGuiPixel(texelsPerGuiPixel)) {
            return;
        }

        // The glyph is fixed, so an existing texture only needs repainting when it is rebuilt
        PageCanvas.drawInto(enclosing, surface.getTarget(), this.surfaceWidth, RibbonLayout.SURFACE_HEIGHT,
                canvas -> this.paint(canvas, current));
        surface.regenerateMipmaps();
    }

    private void paint(@Nonnull PageCanvas canvas, boolean current) {
        RibbonColors colors = current ? CURRENT_COLORS : OTHER_COLORS;
        // Managed, so every cell lands in one batch rather than drawing on its own
        canvas.drawManaged(() -> {
            for (int row = 0; row < RibbonLayout.SURFACE_HEIGHT; row++) {
                for (int column = 0; column < this.surfaceWidth; column++) {
                    int color = this.cellColor(column, row, colors, current);
                    if (color != 0) {
                        canvas.fill(column, row, column + 1, row + 1, color);
                    }
                }
            }
        });

        // A sprite blit draws at once and leaves blending as it finds it; blended over the cleared surface, its color
        // lands multiplied by its own alpha
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        canvas.blitSprite(this.glyphSprite, this.glyphLeftColumn, RibbonLayout.GLYPH_TOP_ROW, GLYPH_SIZE, GLYPH_SIZE);
        RenderSystem.disableBlend();
    }

    /**
     * The cell's color, or 0 where the ribbon leaves it clear.
     */
    private int cellColor(int column, int row, @Nonnull RibbonColors colors, boolean current) {
        if (RibbonLayout.isBandCell(column, row, this.bandLength)) {
            int bandRow = row - 1;
            if (bandRow == 0) {
                return colors.high();
            }
            return bandRow == RibbonLayout.BAND_HEIGHT - 1 ? colors.low() : colors.middle();
        }
        if (RibbonLayout.isOutlineCell(column, row, this.bandLength)) {
            return colors.outline();
        }
        // The shadow is the ribbon's silhouette moved 1 px right and down, showing wherever the ribbon is not
        boolean underSilhouette = RibbonLayout.isBandCell(column - 1, row - 1, this.bandLength)
                || RibbonLayout.isOutlineCell(column - 1, row - 1, this.bandLength);
        return current && underSilhouette ? SHADOW_COLOR : 0;
    }

    /**
     * A ribbon's colors: its band's top row is high, its bottom row low, and the rows between middle.
     */
    private record RibbonColors(int high, int middle, int low, int outline) {
    }

}
