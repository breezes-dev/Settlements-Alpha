package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * What lies at a page pixel, as a page's hit test reports it.
 *
 * @param hoverItem         the nonempty item whose own tooltip is the hover box; null where the box is text alone or absent
 * @param hoverText         the hover box's text, placed after the item's tooltip lines when there is an item; null where
 *                          nothing needs one, because everything there is printed in full or scrolls into view
 * @param advancedHoverText text that ends the hover box while the game's advanced tooltips are on, and is not shown
 *                          otherwise; null where there is none. It never makes a box of its own: where the hover box is
 *                          absent, it is absent
 * @param narration         what the narrator says for it; null where it says nothing
 * @param click             what a click on it does; null where a click does nothing
 */
@ClientSide
@Builder
public record PageHit(@Nullable ItemStack hoverItem,
                      @Nullable Component hoverText,
                      @Nullable Component advancedHoverText,
                      @Nullable Component narration,
                      @Nullable PageClick click) {

    /**
     * @throws IllegalArgumentException if the hover item is present but empty
     */
    public PageHit {
        Validate.isTrue(hoverItem == null || !hoverItem.isEmpty(), "A page hit's hover item must not be empty");
    }

}
