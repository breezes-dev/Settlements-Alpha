package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * A grade shown as square pips filled from left to right. Unfilled pips remain visible in faint ink.
 * The node has no hit target or narration.
 */
@ClientSide
public final class PagePipsNode extends PageNode {

    public static final int PIP_COUNT = 5;

    private static final int PIP_SIZE = 3;
    private static final int PIP_PITCH = 5;

    private final int filledPips;

    /**
     * @param filledPips the number of filled pips, from zero to {@link #PIP_COUNT}, inclusive
     * @param left       the page x-coordinate of the first pip's left edge
     * @throws IllegalArgumentException if the filled count is outside the supported range
     */
    public PagePipsNode(int filledPips, int left) {
        super(left, (PIP_COUNT - 1) * PIP_PITCH + PIP_SIZE);
        Validate.isTrue(filledPips >= 0 && filledPips <= PIP_COUNT, "filledPips must be from 0 to %d, was %d",
                PIP_COUNT, filledPips);
        this.filledPips = filledPips;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        return PIP_SIZE;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        for (int pipIndex = 0; pipIndex < PIP_COUNT; pipIndex++) {
            int pipLeft = this.getLeft() + pipIndex * PIP_PITCH;
            int ink = pipIndex < this.filledPips ? PageInks.PRIMARY : PageInks.FAINT;
            canvas.fill(pipLeft, this.getTop(), pipLeft + PIP_SIZE, this.getTop() + PIP_SIZE, ink);
        }
    }

}
