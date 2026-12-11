package dev.breezes.settlements.presentation.ui.pages;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The grounds things are printed on and made of, as opaque ARGB colors.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageGrounds {

    /**
     * The darkest a page's reading field may get, and the color every ink's contrast is measured against.
     */
    public static final int READING_FLOOR = 0xFFE4D19E;

    /**
     * Page paper at its lightest.
     */
    public static final int PAGE_PAPER_HIGH = 0xFFF0E2B6;

    /**
     * The outermost pixel of page paper, along its edges.
     */
    public static final int PAGE_PAPER_EDGE = 0xFFA8874D;

}
