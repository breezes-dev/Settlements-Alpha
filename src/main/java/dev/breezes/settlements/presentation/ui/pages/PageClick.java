package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;

/**
 * What a click on a part of a page does.
 */
@ClientSide
@FunctionalInterface
public interface PageClick {

    /**
     * Performs the click once. Requires the render thread.
     *
     * @return what the click asks of whatever holds the page
     */
    Outcome perform();

    enum Outcome {

        /**
         * Nothing was done, and the reader should be told so.
         */
        REFUSED,

        /**
         * The click was carried out, and the book should close to show it.
         */
        CLOSE_BOOK

    }

}
