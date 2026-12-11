package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A column-wide block of wrapped body text with an inset scroll thumb when the rows overflow. Its height is the
 * centering region's height when specified and the visible rows' height otherwise.
 * <p>
 * For hit testing and wheel input, the visible row region spans the full node width from the first visible row's top
 * to the last visible row's bottom.
 */
@ClientSide
public final class PageTextBlockNode extends PageNode {

    /**
     * The maximum shortfall from a whole notch that counts as rounding error, in notches.
     */
    private static final double WHEEL_NOTCH_ROUNDING_TOLERANCE = 1.0E-6;

    private final List<PageParagraph> paragraphs;
    private final int declaredLines;
    private final boolean centeredOnLines;
    private final int regionHeightToCenterIn;

    /**
     * The wrapped text and its scroll state, or null before layout.
     */
    @Nullable
    private PageTextBlock textBlock;

    /**
     * The page y-coordinate of the first visible row's top edge.
     */
    private int rowsTop;

    /**
     * The signed fractional remainder of accumulated wheel input, in notches.
     */
    private double partialWheelNotches;

    /**
     * @param paragraphs             the paragraphs in display order
     * @param declaredLines          the maximum number of visible rows, at least one
     * @param centeredOnLines        whether to center rows within the wrap width when they fit
     * @param regionHeightToCenterIn the vertical centering height in page pixels, at least the height of the declared
     *                               rows. Use zero to start the rows at the node's top.
     */
    @Builder
    private PageTextBlockNode(@Nonnull List<PageParagraph> paragraphs,
                              int declaredLines,
                              boolean centeredOnLines,
                              int regionHeightToCenterIn) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        Validate.isTrue(declaredLines >= 1, "declaredLines must be at least 1, was %d", declaredLines);
        // Reserve enough height for the maximum visible row count so the rows stay inside the node's bounds
        Validate.isTrue(regionHeightToCenterIn == 0
                        || regionHeightToCenterIn >= declaredLines * PageTextBlock.ROW_HEIGHT,
                "regionHeightToCenterIn must be 0 or hold the declared lines, was %d for %d lines",
                regionHeightToCenterIn, declaredLines);
        this.paragraphs = List.copyOf(paragraphs);
        this.declaredLines = declaredLines;
        this.centeredOnLines = centeredOnLines;
        this.regionHeightToCenterIn = regionHeightToCenterIn;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        PageTextBlock laidOut = PageTextBlock.layOut(this.paragraphs, this.declaredLines, PageColumn.TEXT_WIDTH,
                this.centeredOnLines, font::width);
        this.textBlock = laidOut;
        boolean centeredInRegion = this.regionHeightToCenterIn > 0;
        this.rowsTop = centeredInRegion ? top + laidOut.getTopToCenterIn(this.regionHeightToCenterIn) : top;

        // Use the original paragraphs so narration covers the full text regardless of wrapping or scroll position
        String fullText = this.paragraphs.stream()
                .map(PageParagraph::text)
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining("\n"));
        if (fullText.isEmpty()) {
            this.setHit(null);
        } else {
            this.setHit(PageHit.builder()
                    .narration(Component.literal(fullText))
                    .build());
        }
        return centeredInRegion ? this.regionHeightToCenterIn : laidOut.getHeightInPixels();
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        PageTextBlock laidOut = this.requireLaidOut();
        for (int visibleRow = 0; visibleRow < laidOut.getVisibleRowCount(); visibleRow++) {
            canvas.drawString(font, laidOut.getVisibleRowText(visibleRow),
                    PageColumn.TEXT_LEFT + laidOut.getVisibleRowOffsetX(visibleRow),
                    this.rowsTop + laidOut.getVisibleRowOffsetY(visibleRow),
                    laidOut.getVisibleRowColor(visibleRow), false);
        }
        if (laidOut.isScrollable()) {
            int thumbTop = this.rowsTop + laidOut.getThumbTop();
            canvas.fill(PageTextBlock.THUMB_LEFT, thumbTop, PageTextBlock.THUMB_LEFT + PageTextBlock.THUMB_WIDTH,
                    thumbTop + laidOut.getThumbHeight(), PageInks.FAINT);
        }
    }

    /**
     * Returns a hit within the visible row region when any paragraph contains text. The hit carries the full text for
     * narration and null hover text.
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (!this.rowsContain(pageX, pageY)) {
            return null;
        }
        return super.hitTestAt(pageX, pageY);
    }

    /**
     * Returns this block for pixels in the visible row region when the text exceeds the visible row limit, including
     * at either end of the scroll range.
     */
    @Nullable
    @Override
    public PageTextBlockNode findScrollingBlockAt(int pageX, int pageY) {
        if (this.textBlock == null || !this.textBlock.isScrollable() || !this.rowsContain(pageX, pageY)) {
            return null;
        }
        return this;
    }

    /**
     * Moves the visible window by one row per accumulated whole wheel notch, clamped to the scroll range. Fractional
     * movement carries over between calls. Whole notches are consumed even at the scroll limits.
     *
     * @param wheelAmount the wheel's movement in notches, positive toward the start of the text
     * @return whether the scroll position changed
     * @throws IllegalStateException if the block is not laid out
     */
    public boolean scrollByWheel(double wheelAmount) {
        PageTextBlock laidOut = this.requireLaidOut();
        // Accumulate small trackpad events so they can add up to a whole notch
        this.partialWheelNotches += wheelAmount;
        // Compensate for floating-point rounding that leaves the magnitude just short of a whole notch
        int wholeNotches = (int) (this.partialWheelNotches
                + Math.copySign(WHEEL_NOTCH_ROUNDING_TOLERANCE, this.partialWheelNotches));
        if (wholeNotches == 0) {
            return false;
        }
        this.partialWheelNotches -= wholeNotches;
        return laidOut.scrollBy(-wholeNotches);
    }

    @Override
    public void keepScrollFrom(@Nonnull PageNode previous) {
        if (!(previous instanceof PageTextBlockNode previousBlock)) {
            return;
        }
        PageTextBlock laidOut = this.requireLaidOut();
        PageTextBlock previousLaidOut = previousBlock.requireLaidOut();
        if (!previousBlock.paragraphs.equals(this.paragraphs)) {
            return;
        }
        laidOut.scrollBy(previousLaidOut.getScrollOffset() - laidOut.getScrollOffset());
    }

    private boolean rowsContain(int pageX, int pageY) {
        if (this.textBlock == null) {
            return false;
        }
        return this.contains(pageX, pageY)
                && pageY >= this.rowsTop && pageY < this.rowsTop + this.textBlock.getHeightInPixels();
    }

    private PageTextBlock requireLaidOut() {
        Validate.validState(this.textBlock != null, "The text block node is not laid out");
        return this.textBlock;
    }

}
