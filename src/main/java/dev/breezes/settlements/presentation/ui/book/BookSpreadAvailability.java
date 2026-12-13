package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The rule that decides whether a spread can be opened, given the villager's facts.
 */
@ClientSide
@FunctionalInterface
public interface BookSpreadAvailability {

    /**
     * An availability rule that allows the spread to open for any facts.
     */
    BookSpreadAvailability ALWAYS = facts -> null;

    /**
     * The reason the spread cannot be opened, or null if it can.
     *
     * @param facts the villager's facts, any of whose groups may be missing
     */
    @Nullable
    Component unavailableReason(@Nonnull VillagerBookFacts facts);

}
