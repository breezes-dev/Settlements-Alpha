package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Reserves the same area for a decoration sprite or an empty outline. It has no hit target or narration.
 * <p>
 * Layout supplies the node's top. The node uses its slot's left edge and dimensions.
 */
@ClientSide
public final class PageDecorationSlotNode extends PageNode {

    private static final int DASH_LENGTH = 2;
    private static final int DASH_GAP = 2;

    private final PageDecorationSlot slot;

    @Nullable
    private final ResourceLocation sprite;

    /**
     * @param sprite the ID of a drawing sized for the slot, or null for a faint dashed outline
     */
    public PageDecorationSlotNode(@Nonnull PageDecorationSlot slot, @Nullable ResourceLocation sprite) {
        super(Validate.notNull(slot, "A decoration slot node needs its slot").getLeft(), slot.getWidth());
        this.slot = slot;
        this.sprite = sprite;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        return this.slot.getHeight();
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        if (this.sprite != null) {
            canvas.blitSprite(this.sprite, this.getLeft(), this.getTop(), this.getWidth(), this.getHeight());
            return;
        }
        this.drawDashedOutline(canvas);
    }

    private void drawDashedOutline(@Nonnull PageCanvas canvas) {
        int left = this.getLeft();
        int top = this.getTop();
        int right = left + this.getWidth();
        int bottom = top + this.getHeight();
        for (int offset = 0; offset < this.getWidth(); offset += DASH_LENGTH + DASH_GAP) {
            int dashEnd = left + Math.min(offset + DASH_LENGTH, this.getWidth());
            canvas.fill(left + offset, top, dashEnd, top + 1, PageInks.FAINT);
            canvas.fill(left + offset, bottom - 1, dashEnd, bottom, PageInks.FAINT);
        }
        for (int offset = 0; offset < this.getHeight(); offset += DASH_LENGTH + DASH_GAP) {
            int dashEnd = top + Math.min(offset + DASH_LENGTH, this.getHeight());
            canvas.fill(left, top + offset, left + 1, dashEnd, PageInks.FAINT);
            canvas.fill(right - 1, top + offset, right, dashEnd, PageInks.FAINT);
        }
    }

}
