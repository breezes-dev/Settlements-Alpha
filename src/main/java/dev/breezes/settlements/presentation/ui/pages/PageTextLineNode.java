package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * A single line fitted to its assigned width with a uniform color and weight.
 * <p>
 * Nonempty text provides a narration hit anywhere in the assigned row. The hit shows the given hover text, or else the
 * original text when the line is shortened. Empty text provides no hit.
 */
@ClientSide
public final class PageTextLineNode extends PageNode {

    private final Component text;
    private final int ink;
    private final boolean bold;
    private final Component narration;

    @Nullable
    private final Component hoverText;

    /**
     * The component prepared for drawing, or null before layout.
     */
    @Nullable
    private Component drawnLine;

    /**
     * @param text      the original text, which may be empty
     * @param ink       an opaque ARGB color, such as one from {@link PageInks}
     * @param bold      whether to draw the text in bold
     * @param left      the page x-coordinate of the row's left edge
     * @param roomWidth the maximum rendered width in page pixels, at least one
     * @param narration the narration for a hit, or null to narrate the original text
     * @param hoverText the hover text for a hit, or null to show the original text only when the line is shortened
     */
    @Builder
    private PageTextLineNode(@Nonnull Component text, int ink, boolean bold, int left, int roomWidth,
                             @Nullable Component narration, @Nullable Component hoverText) {
        super(left, roomWidth);
        Validate.notNull(text, "A text line needs its text");
        Validate.isTrue(ink >>> 24 == 0xFF, "ink must be an opaque ARGB color, was %08X", ink);
        Validate.isTrue(roomWidth >= 1, "roomWidth must be at least 1, was %d", roomWidth);
        this.text = text;
        this.ink = ink;
        this.bold = bold;
        this.narration = Objects.requireNonNullElse(narration, text);
        this.hoverText = hoverText;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        String fullText = this.text.getString();
        // Measure each candidate at its rendered weight so bold glyphs fit within the assigned width
        String fittedText = OneLineFitting.fitToRoom(fullText, this.getWidth(),
                candidate -> font.width(this.styledLine(candidate)));
        this.drawnLine = this.styledLine(fittedText);
        if (fullText.isEmpty()) {
            this.setHit(null);
        } else {
            Component hitHoverText = this.hoverText;
            if (hitHoverText == null && !fittedText.equals(fullText)) {
                hitHoverText = this.text;
            }
            this.setHit(PageHit.builder()
                    .hoverText(hitHoverText)
                    .narration(this.narration)
                    .build());
        }
        return PageTextBlock.ROW_HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        canvas.drawString(font, this.drawnLine, this.getLeft(), this.getTop(), this.ink, false);
    }

    private Component styledLine(@Nonnull String line) {
        if (!this.bold) {
            return Component.literal(line);
        }
        return Component.literal(line).withStyle(ChatFormatting.BOLD);
    }

}
