package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * One page of the villager's book: a 2D layout in page-local GUI px, drawn onto a page canvas and asked about at page
 * pixels, with (0, 0) at its top-left corner. Its grid never changes with the book's size on screen.
 */
@ClientSide
public interface BookPage {

    /**
     * Every page's width in GUI px.
     */
    int WIDTH = 162;

    /**
     * Every page's height in GUI px.
     */
    int HEIGHT = 200;

    /**
     * How far the reading field lies inside every page's top, bottom, and outer edges, in GUI px. The reading field is
     * the part of a page that all text drawn on its paper lies in.
     */
    int READING_FIELD_EDGE_INSET = 4;

    /**
     * How far the reading field lies inside every page's gutter edge, in GUI px.
     */
    int READING_FIELD_GUTTER_INSET = 3;

    /**
     * Draws the whole page onto a canvas that starts cleared.
     */
    void draw(@Nonnull PageCanvas canvas);

    /**
     * Returns whether the page would draw differently now than in its last drawing, because its content or scroll
     * changed or because something it shows changes with time.
     * <p>
     * It allocates nothing, since it runs on every frame the page is shown.
     */
    boolean needsRedraw();

    /**
     * What lies at the page pixel; null where nothing there answers. It allocates nothing in this mod's code, apart
     * from laying out content the page has marked stale: the answers are built when the page lays out, since it runs
     * on every frame the cursor is over the page.
     */
    @Nullable
    PageHit hitTestAt(int pageX, int pageY);

    /**
     * Scrolls whatever scrolls at the page pixel by the wheel's movement, positive away from the player.
     *
     * @return whether something at the page pixel takes the wheel
     */
    boolean scrollAt(int pageX, int pageY, double wheelAmount);

}
