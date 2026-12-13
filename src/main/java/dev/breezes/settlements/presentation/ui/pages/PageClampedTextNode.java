package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Regular-weight text wrapped to a width and clamped to a number of lines. It never scrolls.
 * <p>
 * Text that wraps to the declared lines or fewer takes only the lines it uses. Longer text draws the declared lines,
 * the last holding the rest of the text, fitted with an ellipsis. Nonempty text provides a narration hit over the whole
 * block, which shows the full text on hover only when the text was cut. Empty text has no lines, no height, and no hit.
 */
@ClientSide
public final class PageClampedTextNode extends PageNode {

    private final Component text;
    private final int ink;
    private final int declaredLines;

    /**
     * The lines prepared for drawing, or empty before layout.
     */
    private List<Component> drawnLines = List.of();

    /**
     * @param text          the full text, which may be empty
     * @param ink           an opaque ARGB color, such as one from {@link PageInks}
     * @param left          the page x-coordinate of the block's left edge
     * @param wrapWidth     the width to wrap and fit the text to in page pixels, at least one
     * @param declaredLines the most lines drawn, at least one
     */
    @Builder
    private PageClampedTextNode(@Nonnull Component text, int ink, int left, int wrapWidth, int declaredLines) {
        super(left, wrapWidth);
        Validate.notNull(text, "A clamped text block needs its text");
        Validate.isTrue(ink >>> 24 == 0xFF, "ink must be an opaque ARGB color, was %08X", ink);
        Validate.isTrue(wrapWidth >= 1, "wrapWidth must be at least 1, was %d", wrapWidth);
        Validate.isTrue(declaredLines >= 1, "declaredLines must be at least 1, was %d", declaredLines);
        this.text = text;
        this.ink = ink;
        this.declaredLines = declaredLines;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(this.text.getString(), this.getWidth(),
                this.declaredLines, font::width);
        List<Component> lines = new ArrayList<>();
        for (String line : clamped.lines()) {
            lines.add(Component.literal(line));
        }
        this.drawnLines = lines;

        if (lines.isEmpty()) {
            this.setHit(null);
        } else {
            this.setHit(PageHit.builder()
                    .hoverText(clamped.cut() ? this.text : null)
                    .narration(this.text)
                    .build());
        }
        return lines.size() * PageTextBlock.ROW_HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        for (int row = 0; row < this.drawnLines.size(); row++) {
            int rowTop = this.getTop() + row * PageTextBlock.ROW_HEIGHT;
            canvas.drawString(font, this.drawnLines.get(row), this.getLeft(), rowTop, this.ink, false);
        }
    }

}
