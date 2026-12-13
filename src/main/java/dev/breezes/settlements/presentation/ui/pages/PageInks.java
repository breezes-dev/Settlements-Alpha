package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The inks text and marks are drawn in on paper, as opaque ARGB colors. Resource packs cannot replace them, so their
 * contrast against the reading floor holds under any pack.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageInks {

    /**
     * Names, titles, values, and anything acted on.
     */
    public static final int PRIMARY = 0xFF3B2716;

    /**
     * Keys, labels, intros, origins, notes, stated absences, and scribbles. It recedes from the primary ink by
     * lightness alone.
     */
    public static final int SECONDARY = 0xFF6D573B;

    /**
     * The villager's own words, such as the reasons it gives.
     */
    public static final int REASON = 0xFF6B4423;

    /**
     * Banner labels, the one text drawn on leather rather than paper.
     */
    public static final int BANNER_LABEL = 0xFFF0E2B6;

    /**
     * Rules, empty pips, bar tracks, well borders, scroll thumbs, and placeholder outlines. Never text: it sits too
     * close to the reading floor to be read.
     */
    public static final int FAINT = 0xFFB39D74;

}
