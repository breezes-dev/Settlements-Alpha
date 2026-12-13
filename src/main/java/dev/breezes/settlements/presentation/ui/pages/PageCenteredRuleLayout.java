package dev.breezes.settlements.presentation.ui.pages;

/**
 * Page x-coordinates for a glyph and label centered together within the row content area. Each rule segment leaves a
 * gap next to the pair and is omitted if the gap leaves no room for the segment.
 */
public record PageCenteredRuleLayout(int glyphLeft, int labelLeft, int leftRuleRight, int rightRuleLeft) {

    public static final int LEFT = PageColumn.LEFT;

    /**
     * The row's height including vertical padding.
     */
    public static final int HEIGHT = 15;

    /**
     * The vertical padding above and below the line.
     */
    public static final int AIR = 3;

    /**
     * The vertical offset from the top of the text line to the rule segments.
     */
    public static final int RULE_OFFSET = 4;

    private static final int GLYPH_AND_GAP = PageRuleGlyph.SIZE + 2;
    private static final int RULE_GAP = 3;

    /**
     * The maximum label width that keeps the glyph and label inside the row.
     */
    public static final int LABEL_ROOM = PageColumn.ROW_CONTENT_RIGHT - LEFT - GLYPH_AND_GAP;

    /**
     * Lays out the centered pair and the rule segments.
     *
     * @param labelWidth the measured width of a nonempty label in page pixels, including trailing glyph spacing
     */
    public static PageCenteredRuleLayout of(int labelWidth) {
        // Exclude trailing spacing so the pair is centered on its visible width
        int inkWidth = labelWidth - 1;
        int glyphLeft = LEFT + Math.floorDiv(PageColumn.ROW_CONTENT_RIGHT - LEFT - (GLYPH_AND_GAP + inkWidth), 2);
        int labelLeft = glyphLeft + GLYPH_AND_GAP;
        return new PageCenteredRuleLayout(glyphLeft, labelLeft, glyphLeft - RULE_GAP,
                labelLeft + inkWidth + RULE_GAP);
    }

    public boolean hasLeftRule() {
        return this.leftRuleRight > LEFT;
    }

    public boolean hasRightRule() {
        return this.rightRuleLeft < PageColumn.ROW_CONTENT_RIGHT;
    }

}
