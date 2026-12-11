package dev.breezes.settlements.presentation.ui.pages;

import lombok.Getter;
import org.apache.commons.lang3.Validate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * A layout of wrapped page text with a visible window that scrolls by whole rows.
 * <p>
 * Wrapped rows are fixed at construction. Visible row indexes start at zero at the top of the window and end before
 * {@link #getVisibleRowCount()}. Queries for visible rows and scrollbar geometry allocate no objects.
 * Concurrent access requires external synchronization.
 */
public final class PageTextBlock {

    /**
     * The height of one text row in page pixels.
     */
    public static final int ROW_HEIGHT = 9;

    /**
     * The horizontal position of the scroll thumb's left edge in page pixels, inside the content column.
     */
    public static final int THUMB_LEFT = 155;

    public static final int THUMB_WIDTH = 2;

    /**
     * The reduction in wrap width for scrolling text, in page pixels. Text wrapped to the column leaves one pixel
     * before the thumb.
     */
    static final int SCROLLING_WRAP_NARROWING = PageColumn.TEXT_LEFT + PageColumn.TEXT_WIDTH + 1 - THUMB_LEFT;

    private static final int THUMB_MINIMUM_HEIGHT = 8;

    /**
     * Alpha multipliers in order from the window edge inward.
     */
    private static final float[] FADE_ALPHA_FRACTIONS = {0.15F, 0.45F, 0.80F};

    /**
     * How many rows fade at a cut edge.
     */
    static final int FADE_ROW_COUNT = FADE_ALPHA_FRACTIONS.length;

    private static final int MINIMUM_HONORED_ALPHA_BYTE = 4;

    private final String[] rowTexts;
    private final int[] rowInks;
    private final int[] rowOffsetsX;
    private final int declaredLines;

    /**
     * The number of rows in the window, capped at the declared line count.
     */
    @Getter
    private final int visibleRowCount;

    /**
     * The height of the visible rows in page pixels.
     */
    @Getter
    private final int heightInPixels;

    /**
     * The number of rows above the visible window.
     */
    @Getter
    private int scrollOffset;

    private PageTextBlock(String[] rowTexts, int[] rowInks, int[] rowOffsetsX, int declaredLines) {
        this.rowTexts = rowTexts;
        this.rowInks = rowInks;
        this.rowOffsetsX = rowOffsetsX;
        this.declaredLines = declaredLines;
        this.visibleRowCount = Math.min(rowTexts.length, declaredLines);
        this.heightInPixels = this.visibleRowCount * ROW_HEIGHT;
    }

    /**
     * Wraps paragraphs with one blank row between them. Uses the supplied width when the text fits the declared row
     * limit and reduces it by {@link #SCROLLING_WRAP_NARROWING} when the block needs to scroll. The reduced width
     * leaves room for the thumb.
     * <p>
     * Separators count toward the visible row limit. Paragraphs with empty text contribute no rows or separators.
     *
     * @param paragraphs      the paragraphs in display order
     * @param declaredLines   the maximum number of visible rows, at least one
     * @param wrapWidth       the width before reserving room for the thumb, in the units widthOfText measures
     * @param centeredOnLines whether to center rows that fit within the width they wrap to. All other rows align left.
     * @param widthOfText     a function that measures the rendered width of each supplied string
     * @return the block with its scroll offset set to zero
     * @throws IllegalArgumentException if declaredLines is less than 1, or wrapWidth leaves a scrolling block's width
     *                                  below 1
     */
    public static PageTextBlock layOut(List<PageParagraph> paragraphs,
                                       int declaredLines,
                                       int wrapWidth,
                                       boolean centeredOnLines,
                                       ToIntFunction<String> widthOfText) {
        Validate.isTrue(declaredLines >= 1, "declaredLines must be at least 1, was %d", declaredLines);
        Validate.isTrue(wrapWidth > SCROLLING_WRAP_NARROWING, "wrapWidth must be over %d, was %d",
                SCROLLING_WRAP_NARROWING, wrapWidth);

        PageTextBlock fullWidth = wrap(paragraphs, declaredLines, wrapWidth, centeredOnLines, widthOfText);
        if (!fullWidth.isScrollable()) {
            return fullWidth;
        }
        // Narrower wrapping can add rows, so use the full width to decide whether the block needs to scroll
        return wrap(paragraphs, declaredLines, wrapWidth - SCROLLING_WRAP_NARROWING, centeredOnLines, widthOfText);
    }

    private static PageTextBlock wrap(List<PageParagraph> paragraphs,
                                      int declaredLines,
                                      int wrapWidth,
                                      boolean centeredOnLines,
                                      ToIntFunction<String> widthOfText) {
        List<String> texts = new ArrayList<>();
        List<Integer> inks = new ArrayList<>();
        for (PageParagraph paragraph : paragraphs) {
            List<String> paragraphLines = PageLineBreaking.breakIntoLines(paragraph.text(), wrapWidth, widthOfText);
            if (paragraphLines.isEmpty()) {
                continue;
            }
            if (!texts.isEmpty()) {
                texts.add("");
                inks.add(paragraph.ink());
            }
            for (String line : paragraphLines) {
                texts.add(line);
                inks.add(paragraph.ink());
            }
        }

        int[] offsetsX = new int[texts.size()];
        if (centeredOnLines) {
            for (int row = 0; row < offsetsX.length; row++) {
                // Anchoring an overwide row at the left edge keeps its start within the block
                offsetsX[row] = Math.max(0, (wrapWidth - widthOfText.applyAsInt(texts.get(row))) / 2);
            }
        }
        return new PageTextBlock(texts.toArray(new String[0]),
                inks.stream().mapToInt(Integer::intValue).toArray(),
                offsetsX,
                declaredLines);
    }

    /**
     * Returns whether any rows lie outside the visible window.
     */
    public boolean isScrollable() {
        return this.rowTexts.length > this.declaredLines;
    }

    /**
     * Returns the number of rows between the top and bottom scroll positions.
     */
    public int getMaximumScrollOffset() {
        return Math.max(0, this.rowTexts.length - this.declaredLines);
    }

    /**
     * Moves the visible window and clamps the result to the valid scroll range.
     *
     * @param rowsDown the number of rows to move, positive down and negative up
     * @return true if the window moved
     */
    public boolean scrollBy(int rowsDown) {
        // Add in long so a large scroll request cannot overflow before clamping
        int clamped = Math.clamp((long) this.scrollOffset + rowsDown, 0, this.getMaximumScrollOffset());
        if (clamped == this.scrollOffset) {
            return false;
        }
        this.scrollOffset = clamped;
        return true;
    }

    /**
     * Returns the top offset that centers the block vertically in the region, in page pixels relative to the region's
     * top. The offset is negative when the block is taller than the region. An odd height difference rounds toward
     * the top.
     *
     * @param regionHeight the region's height in page pixels
     */
    public int getTopToCenterIn(int regionHeight) {
        return Math.floorDiv(regionHeight - this.heightInPixels, 2);
    }

    public String getVisibleRowText(int visibleRow) {
        return this.rowTexts[this.scrollOffset + visibleRow];
    }

    /**
     * Returns the horizontal offset of the row's left edge from the block's left edge, in page pixels.
     */
    public int getVisibleRowOffsetX(int visibleRow) {
        return this.rowOffsetsX[this.scrollOffset + visibleRow];
    }

    /**
     * Returns the vertical offset of the row's top edge from the block's top edge, in page pixels.
     */
    public int getVisibleRowOffsetY(int visibleRow) {
        return visibleRow * ROW_HEIGHT;
    }

    /**
     * Returns the visible row's alpha multiplier. Hidden rows above or below the window cause a fade at that edge.
     * The fade is strongest nearest the edge. Where fades overlap, the lower multiplier applies. Unfaded rows have
     * a multiplier of 1.
     */
    public float getVisibleRowAlphaFraction(int visibleRow) {
        float fraction = 1.0F;
        if (this.scrollOffset > 0 && visibleRow < FADE_ROW_COUNT) {
            fraction = Math.min(fraction, FADE_ALPHA_FRACTIONS[visibleRow]);
        }

        int rowsFromBottom = this.visibleRowCount - 1 - visibleRow;
        if (this.scrollOffset < this.getMaximumScrollOffset() && rowsFromBottom < FADE_ROW_COUNT) {
            fraction = Math.min(fraction, FADE_ALPHA_FRACTIONS[rowsFromBottom]);
        }

        return fraction;
    }

    /**
     * Returns the visible row's ARGB color with its paragraph's RGB channels and its alpha scaled by the edge fade.
     * The alpha byte is at least {@link #MINIMUM_HONORED_ALPHA_BYTE}.
     */
    public int getVisibleRowColor(int visibleRow) {
        int ink = this.rowInks[this.scrollOffset + visibleRow];
        int scaledAlpha = Math.round(((ink >>> 24) & 0xFF) * this.getVisibleRowAlphaFraction(visibleRow));
        // Clamp after scaling so the renderer cannot treat a near-zero alpha byte as fully opaque (P12)
        return (Math.max(MINIMUM_HONORED_ALPHA_BYTE, scaledAlpha) << 24) | (ink & 0x00FFFFFF);
    }

    /**
     * Returns the scroll thumb's height in page pixels, or zero when all rows fit. The thumb scales with the fraction
     * of content visible, subject to {@link #THUMB_MINIMUM_HEIGHT} and capped at the block height.
     */
    public int getThumbHeight() {
        if (!this.isScrollable()) {
            return 0;
        }

        long contentHeight = (long) this.rowTexts.length * ROW_HEIGHT;
        long proportional = Math.round((double) this.heightInPixels * this.heightInPixels / contentHeight);
        return (int) Math.min(this.heightInPixels, Math.max(THUMB_MINIMUM_HEIGHT, proportional));
    }

    /**
     * Returns the scroll thumb's top offset from the block's top, in page pixels, or zero when all rows fit.
     */
    public int getThumbTop() {
        if (!this.isScrollable()) {
            return 0;
        }

        double scrollFraction = (double) this.scrollOffset / this.getMaximumScrollOffset();
        // Reserve the thumb's height so its bottom aligns with the block's bottom at maximum scroll
        return (int) Math.round(scrollFraction * (this.heightInPixels - this.getThumbHeight()));
    }

}
