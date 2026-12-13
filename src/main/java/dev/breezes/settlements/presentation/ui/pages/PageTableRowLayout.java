package dev.breezes.settlements.presentation.ui.pages;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

/**
 * Positions and dimensions of a table row. Vertical positions are relative to the row's top, and horizontal
 * positions are page x-coordinates.
 *
 * @param height     the row's height including vertical padding
 * @param nameRoom   the width available for the name from {@link #NAME_LEFT}
 * @param statusLeft the mark's left edge, the time's left edge when there is no mark, or
 *                   {@link PageColumn#ROW_CONTENT_RIGHT} when there is no time
 * @param timeLeft   the time's left edge, or {@link PageColumn#ROW_CONTENT_RIGHT} when there is no time
 */
public record PageTableRowLayout(int height,
                                 int iconTop,
                                 int firstLineTop,
                                 int secondTextTop,
                                 int nameRoom,
                                 int statusLeft,
                                 int timeLeft) {

    public static final int ICON_LEFT = PageColumn.LEFT;

    /**
     * The page x-coordinate where the first line and the second text start.
     */
    public static final int NAME_LEFT = ICON_LEFT + PageItemIconNode.SIZE + 3;

    /**
     * The width the second text wraps and fits to.
     */
    public static final int SECOND_TEXT_ROOM = PageColumn.ROW_CONTENT_RIGHT - NAME_LEFT;

    /**
     * The vertical padding above and below the row's content.
     */
    public static final int AIR = 3;

    /**
     * The most lines a clamped second text takes.
     */
    public static final int MAXIMUM_SECOND_TEXT_LINES = 2;

    private static final int NAME_GAP = 4;
    private static final int MARK_GAP = 2;
    private static final int FIRST_LINE_BESIDE_ICON = 4;

    /**
     * Lays out a table row from its line count and optional time and mark.
     *
     * @param secondTextLineCount the lines the second text takes, from zero to {@link #MAXIMUM_SECOND_TEXT_LINES}
     * @param hasTime             whether the first line ends in a time
     * @param timeWidth           the measured time width in page pixels, ignored when hasTime is false
     * @param hasMark             whether a mark precedes the time. Requires hasTime to be true.
     * @throws IllegalArgumentException if a mark is given without a time or the line count is out of range
     */
    @Builder
    public static PageTableRowLayout of(int secondTextLineCount, boolean hasTime, int timeWidth, boolean hasMark) {
        Validate.isTrue(secondTextLineCount >= 0 && secondTextLineCount <= MAXIMUM_SECOND_TEXT_LINES,
                "secondTextLineCount must be 0 to %d, was %d", MAXIMUM_SECOND_TEXT_LINES, secondTextLineCount);
        Validate.isTrue(hasTime || !hasMark, "A mark needs a time beside it");

        int contentHeight = secondTextLineCount == 0
                ? PageItemIconNode.SIZE
                : Math.max(PageItemIconNode.SIZE, PageTextBlock.ROW_HEIGHT * (1 + secondTextLineCount));
        int firstLineTop = AIR + (secondTextLineCount == 0 ? FIRST_LINE_BESIDE_ICON : 0);

        int timeLeft = hasTime ? PageColumn.ROW_CONTENT_RIGHT - timeWidth : PageColumn.ROW_CONTENT_RIGHT;
        int statusLeft = hasMark ? timeLeft - MARK_GAP - PageStatusMark.SIZE : timeLeft;
        // Reserve a gap only when the first line also contains a time
        int nameRight = hasTime ? statusLeft - NAME_GAP : PageColumn.ROW_CONTENT_RIGHT;
        return new PageTableRowLayout(contentHeight + 2 * AIR,
                AIR + Math.floorDiv(contentHeight - PageItemIconNode.SIZE, 2),
                firstLineTop,
                firstLineTop + PageTextBlock.ROW_HEIGHT,
                nameRight - NAME_LEFT,
                statusLeft,
                timeLeft);
    }

}
