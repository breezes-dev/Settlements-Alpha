package dev.breezes.settlements.presentation.ui.pages;

/**
 * A paragraph of a text block: its text, which may hold forced `\n` breaks, and the ink it is drawn in.
 *
 * @param ink an opaque ARGB color, one of {@link PageInks}
 */
public record PageParagraph(String text, int ink) {

}
