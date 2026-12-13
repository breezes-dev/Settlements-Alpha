package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A fixed-height row with a glyph followed by a secondary-ink label, centered together and flanked by faint rules
 * where space permits. Any hit in the row narrates the full label and shows it on hover only when shortened.
 */
@ClientSide
public final class PageCenteredRuleNode extends PageNode {

    private final PageRuleGlyph glyph;
    private final Component label;

    /**
     * The horizontal positions of the row's content, or null before layout.
     */
    @Nullable
    private PageCenteredRuleLayout layout;

    /**
     * The fitted label, or null before layout.
     */
    @Nullable
    private String drawnLabel;

    public PageCenteredRuleNode(@Nonnull PageRuleGlyph glyph, @Nonnull Component label) {
        super(PageColumn.LEFT, PageColumn.ROW_CONTENT_RIGHT - PageColumn.LEFT);
        Validate.notNull(glyph, "A centered rule needs its glyph");
        Validate.notNull(label, "A centered rule needs its label");
        Validate.isTrue(!label.getString().isEmpty(), "A centered rule needs a nonempty label");
        this.glyph = glyph;
        this.label = label;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        String fullLabel = this.label.getString();
        this.drawnLabel = OneLineFitting.fitToRoom(fullLabel, PageCenteredRuleLayout.LABEL_ROOM, font::width);
        this.layout = PageCenteredRuleLayout.of(font.width(this.drawnLabel));
        this.setHit(PageHit.builder()
                .hoverText(this.drawnLabel.equals(fullLabel) ? null : this.label)
                .narration(this.label)
                .build());
        return PageCenteredRuleLayout.HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        // A direct check avoids allocating an empty varargs array on each draw
        if (this.layout == null || this.drawnLabel == null) {
            throw new IllegalStateException("The centered rule node is not laid out");
        }
        int lineTop = this.getTop() + PageCenteredRuleLayout.AIR;
        int ruleTop = lineTop + PageCenteredRuleLayout.RULE_OFFSET;
        if (this.layout.hasLeftRule()) {
            canvas.fill(PageCenteredRuleLayout.LEFT, ruleTop, this.layout.leftRuleRight(), ruleTop + 1, PageInks.FAINT);
        }
        if (this.layout.hasRightRule()) {
            canvas.fill(this.layout.rightRuleLeft(), ruleTop, PageColumn.ROW_CONTENT_RIGHT, ruleTop + 1, PageInks.FAINT);
        }
        canvas.blitSprite(this.glyph.getSprite(), this.layout.glyphLeft(), lineTop, PageRuleGlyph.SIZE, PageRuleGlyph.SIZE);
        canvas.drawString(font, this.drawnLabel, this.layout.labelLeft(), lineTop, PageInks.SECONDARY, false);
    }

}
