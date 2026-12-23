package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;

/**
 * A recessed frame for a trait's item icon. It has no hit target or narration.
 */
@ClientSide
public final class PageTraitWellNode extends PageNode {

    public static final int SIZE = 18;

    private final PageItemIconNode icon;

    /**
     * @param iconStack a nonempty stack that must remain unchanged while this node uses it
     * @param left      the page x-coordinate of the frame's left edge
     */
    public PageTraitWellNode(@Nonnull ItemStack iconStack, int left) {
        super(left, SIZE);
        this.icon = new PageItemIconNode(iconStack, left + 1);
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.icon.layOut(font, top + 1);
        return SIZE;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        drawFrame(canvas, this.getLeft(), this.getTop(), SIZE);
        this.icon.draw(canvas, font);
    }

    /**
     * Draws a square recessed frame with cut corners.
     *
     * @param size the side in page pixels
     */
    static void drawFrame(@Nonnull PageCanvas canvas, int left, int top, int size) {
        int right = left + size;
        int bottom = top + size;
        canvas.fill(left + 1, top + 1, right - 1, bottom - 1, PageGrounds.PAGE_PAPER_HIGH);
        canvas.fill(left + 1, top, right - 1, top + 1, PageInks.FAINT);
        canvas.fill(left + 1, bottom - 1, right - 1, bottom, PageInks.FAINT);
        canvas.fill(left, top + 1, left + 1, bottom - 1, PageInks.FAINT);
        canvas.fill(right - 1, top + 1, right, bottom - 1, PageInks.FAINT);
    }

}
