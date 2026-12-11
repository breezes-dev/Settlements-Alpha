package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * A left-to-right progress bar with a faint track and no hit target or narration. While progress is unknown, the bar
 * reserves its layout space without drawing.
 */
@ClientSide
public final class PageProgressBarNode extends PageNode {

    private static final int HEIGHT = 3;

    private final boolean fractionKnown;

    private final int filledWidth;

    /**
     * @param left     the page x-coordinate of the bar's left edge
     * @param width    the bar's width in page pixels, at least one
     * @param fraction the portion to fill, from zero to one inclusive. The filled width rounds to the nearest pixel.
     * @throws IllegalArgumentException if the width or fraction is outside its supported range
     */
    public PageProgressBarNode(int left, int width, double fraction) {
        this(left, width, true, filledWidthOf(width, fraction));
    }

    private PageProgressBarNode(int left, int width, boolean fractionKnown, int filledWidth) {
        super(left, width);
        Validate.isTrue(width >= 1, "width must be at least 1, was %d", width);
        this.fractionKnown = fractionKnown;
        this.filledWidth = filledWidth;
    }

    /**
     * Creates a progress bar with an unknown fill fraction.
     *
     * @param left  the page x-coordinate of the bar's left edge
     * @param width the bar's width in page pixels, at least one
     * @throws IllegalArgumentException if the width is less than one page pixel
     */
    public static PageProgressBarNode withFractionNotYetKnown(int left, int width) {
        return new PageProgressBarNode(left, width, false, 0);
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        return HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        // An empty track would indicate zero progress
        if (!this.fractionKnown) {
            return;
        }
        int left = this.getLeft();
        int top = this.getTop();
        canvas.fill(left, top, left + this.getWidth(), top + HEIGHT, PageInks.FAINT);
        canvas.fill(left, top, left + this.filledWidth, top + HEIGHT, PageInks.PRIMARY);
    }

    private static int filledWidthOf(int width, double fraction) {
        Validate.isTrue(fraction >= 0.0 && fraction <= 1.0, "fraction must be from 0 to 1, was %s", fraction);
        return (int) Math.round(width * fraction);
    }

}
