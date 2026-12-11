package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Availability of villager data for the book's pages.
 */
@ClientSide
public record BookPageState(Kind kind, @Nullable Component unavailableReason) {

    public static final BookPageState AVAILABLE = new BookPageState(Kind.AVAILABLE, null);
    public static final BookPageState LOADING = new BookPageState(Kind.LOADING, null);

    /**
     * @param kind              the availability status
     * @param unavailableReason the explanation for an UNAVAILABLE status, null for other statuses
     * @throws NullPointerException if kind is null
     * @throws IllegalArgumentException if an UNAVAILABLE status has no reason or another status has one
     */
    public BookPageState {
        Validate.notNull(kind, "A page state needs its kind");
        Validate.isTrue((kind == Kind.UNAVAILABLE) == (unavailableReason != null),
                "A page state has a reason exactly when it is unavailable, but %s had %s", kind, unavailableReason);
    }

    /**
     * Creates an unavailable state with the supplied explanation.
     *
     * @param reason the explanation for why the data is unavailable
     * @throws IllegalArgumentException if reason is null
     */
    public static BookPageState unavailable(@Nonnull Component reason) {
        return new BookPageState(Kind.UNAVAILABLE, reason);
    }

    /**
     * Creates an unavailable state with a generic localized reason for a stale book session.
     */
    public static BookPageState unavailableBecauseStale() {
        return unavailable(Component.translatable("ui.settlements.book.unavailable"));
    }

    /**
     * Returns whether the data is unavailable.
     */
    public boolean isUnavailable() {
        return this.kind == Kind.UNAVAILABLE;
    }

    public enum Kind {

        /**
         * Current villager data is available.
         */
        AVAILABLE,

        /**
         * The book is waiting for its initial villager data.
         */
        LOADING,

        /**
         * Current villager data is unavailable.
         */
        UNAVAILABLE

    }

}
