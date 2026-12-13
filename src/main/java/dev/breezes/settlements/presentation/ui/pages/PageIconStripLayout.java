package dev.breezes.settlements.presentation.ui.pages;

/**
 * Horizontal placement for a row of item icons after a label. Only the leading icons that fit entirely within the
 * row content area are shown, in their original order.
 */
public record PageIconStripLayout(int firstIconLeft, int shownIconCount) {

    public static final int LABEL_LEFT = 6;

    public static final int HEIGHT = PageItemIconNode.SIZE;

    /**
     * The offset from the strip's top at which the label is drawn, centering it on the icons.
     */
    public static final int LABEL_TOP_OFFSET = 4;

    /**
     * The distance between one icon's left edge and the next's.
     */
    public static final int PITCH = PageItemIconNode.SIZE + 2;

    private static final int LABEL_GAP = 3;

    /**
     * Lays out the icons after the label.
     *
     * @param labelWidth the nonnegative measured label width in page pixels
     * @param entryCount the nonnegative number of icons available
     */
    public static PageIconStripLayout of(int labelWidth, int entryCount) {
        int firstIconLeft = LABEL_LEFT + labelWidth + LABEL_GAP;
        int shown = 0;
        while (shown < entryCount
                && firstIconLeft + shown * PITCH + PageItemIconNode.SIZE <= PageColumn.ROW_CONTENT_RIGHT) {
            shown++;
        }
        return new PageIconStripLayout(firstIconLeft, shown);
    }

    public int iconLeft(int iconIndex) {
        return this.firstIconLeft + iconIndex * PITCH;
    }

}
