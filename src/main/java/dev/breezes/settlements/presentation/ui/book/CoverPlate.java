package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.breezes.settlements.presentation.ui.pages.OneLineFitting;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.scene.PageSurface;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The card on the front cover's outside that names the book's villager, and its surface. The card is drawn into the
 * surface again only when the surface is rebuilt or another name takes its place.
 * <p>
 * The surface stores premultiplied color, so the card composites with premultiplied blending.
 */
@ClientSide
final class CoverPlate {

    /**
     * The card's width in GUI px.
     */
    static final int WIDTH = 124;

    /**
     * The card's height in GUI px.
     */
    static final int HEIGHT = 51;

    private static final ResourceLocation CARD_PAPER_TEXTURE =
            ResourceLocationUtil.mod("textures/gui/book/cover_plate.png");
    private static final int OUTER_RING_COLOR = 0xFFC8A560;
    private static final int INNER_RING_COLOR = 0xFF5A3D1D;
    /**
     * The widest the name may draw, leaving 5 px of card either side.
     */
    private static final int NAME_ROOM_WIDTH = 114;
    private static final int NAME_LINE_TOP = 22;

    private final PageSurface surface = new PageSurface(WIDTH, HEIGHT);

    @Nullable
    private Component drawnName;

    /**
     * Paints the nameplate if the surface is missing, the requested density changed, or the name is a different
     * component. Painting leaves the main target bound for writing with its viewport.
     *
     * @param enclosing         the GUI pass's graphics, whose pending drawing is flushed before painting
     * @param villagerName      the name to fit on one line
     * @param texelsPerGuiPixel the positive number of texels per GUI pixel
     */
    void ensureDrawn(@Nonnull GuiGraphics enclosing,
                     @Nonnull Component villagerName,
                     @Nonnull Font font,
                     int texelsPerGuiPixel) {
        boolean surfaceRebuilt = this.surface.ensureBuiltForTexelsPerGuiPixel(texelsPerGuiPixel);
        if (!surfaceRebuilt && villagerName == this.drawnName) {
            return;
        }

        PageCanvas.drawInto(enclosing, this.surface.getTarget(), WIDTH, HEIGHT,
                canvas -> drawCard(canvas, villagerName, font));
        this.surface.regenerateMipmaps();
        this.drawnName = villagerName;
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
     * Frees the surface, if built, and forgets the name drawn into it.
     */
    void release() {
        this.surface.release();
        this.drawnName = null;
    }

    private static void drawCard(@Nonnull PageCanvas canvas, @Nonnull Component villagerName, @Nonnull Font font) {
        // Blended over the cleared surface, the card paper's color lands multiplied by its own alpha
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        canvas.blit(CARD_PAPER_TEXTURE, 0, 0, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
        RenderSystem.disableBlend();

        canvas.renderOutline(0, 0, WIDTH, HEIGHT, OUTER_RING_COLOR);
        canvas.renderOutline(1, 1, WIDTH - 2, HEIGHT - 2, INNER_RING_COLOR);

        String fittedName = OneLineFitting.fitToRoom(villagerName.getString(), NAME_ROOM_WIDTH,
                text -> font.width(boldLine(text)));
        Component nameLine = boldLine(fittedName);
        // A line's width counts the pixel after its last glyph, which carries no ink
        int nameInkWidth = font.width(nameLine) - 1;
        canvas.drawString(font, nameLine, (WIDTH - nameInkWidth) / 2, NAME_LINE_TOP, PageInks.PRIMARY, false);
    }

    private static Component boldLine(@Nonnull String text) {
        return Component.literal(text).withStyle(ChatFormatting.BOLD);
    }

}
