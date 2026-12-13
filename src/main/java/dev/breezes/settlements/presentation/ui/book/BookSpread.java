package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * A pair of facing pages that open together within a chapter.
 */
@ClientSide
@Builder
public record BookSpread(Component name,
                         BookPage leftPage,
                         BookPage rightPage,
                         BookSpreadAvailability availability) {

    public BookSpread {
        Validate.notNull(name, "A spread needs a name");
        Validate.notNull(leftPage, "A spread needs a left page");
        Validate.notNull(rightPage, "A spread needs a right page");
        Validate.notNull(availability, "A spread needs an availability rule");
    }

    public BookPage pageOn(@Nonnull PageSide side) {
        return side == PageSide.LEFT ? this.leftPage : this.rightPage;
    }

    /**
     * A spread builder whose availability rule defaults to {@link BookSpreadAvailability#ALWAYS}.
     */
    public static class BookSpreadBuilder {

        private BookSpreadAvailability availability = BookSpreadAvailability.ALWAYS;

    }

}
