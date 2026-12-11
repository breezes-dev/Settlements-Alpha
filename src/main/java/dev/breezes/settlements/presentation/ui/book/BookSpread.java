package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A pair of facing pages that open together within a chapter.
 *
 * @param unavailableReason why the spread cannot be opened; null while it can
 */
@ClientSide
@Builder
public record BookSpread(Component name,
                         BookPage leftPage,
                         BookPage rightPage,
                         @Nullable Component unavailableReason) {

    public BookSpread {
        Validate.notNull(name, "A spread needs a name");
        Validate.notNull(leftPage, "A spread needs a left page");
        Validate.notNull(rightPage, "A spread needs a right page");
    }

    public boolean isAvailable() {
        return this.unavailableReason == null;
    }

    public BookPage pageOn(@Nonnull PageSide side) {
        return side == PageSide.LEFT ? this.leftPage : this.rightPage;
    }

}
