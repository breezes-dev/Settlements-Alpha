package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import javax.annotation.Nonnull;

/**
 * Fits a bold line to its room as the component to draw, ending a cut line in a regular-weight ellipsis because a bold
 * one fills into a bar.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BoldLineFitting {

    /**
     * Fits the line by its width as drawn, with the ellipsis counted at regular weight. The edges are those of
     * {@link OneLineFitting#fitToRoom}.
     *
     * @return the line in bold, followed by a regular-weight ellipsis when it was cut
     */
    public static Component fitToRoom(@Nonnull String line, int roomWidth, @Nonnull Font font) {
        OneLineFitting.FittedLine fitted = OneLineFitting.fitToRoomInTwoParts(line, roomWidth,
                (keptText, ending) -> font.width(composeLine(keptText, ending)));
        return composeLine(fitted.keptText(), fitted.ending());
    }

    /**
     * Returns the kept text in bold followed by the ending in regular weight. A child component inherits its parent's
     * style, so the ending sets bold off explicitly.
     */
    private static Component composeLine(@Nonnull String keptText, @Nonnull String ending) {
        return Component.literal(keptText).withStyle(ChatFormatting.BOLD)
                .append(Component.literal(ending).withStyle(Style.EMPTY.withBold(false)));
    }

}
