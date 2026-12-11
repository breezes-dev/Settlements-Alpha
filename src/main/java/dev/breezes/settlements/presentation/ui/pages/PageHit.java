package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * What lies at a page pixel, as a page's hit test reports it.
 *
 * @param hoverText the hover box's text; null where nothing needs one, because everything there is printed in full or
 *                  scrolls into view
 * @param narration what the narrator says for it; null where it says nothing
 */
@ClientSide
@Builder
public record PageHit(@Nullable Component hoverText, @Nullable Component narration) {
}
