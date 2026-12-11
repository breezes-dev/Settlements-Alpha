package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A page heading that fits bold text on one line above a faint rule spanning the content column.
 */
@ClientSide
public final class PageRuledHeadingNode extends PageNode {

    private final PageTextLineNode line;

    public PageRuledHeadingNode(@Nonnull Component text) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        this.line = PageTextLineNode.builder()
                .text(text)
                .ink(PageInks.PRIMARY)
                .bold(true)
                .left(PageColumn.TEXT_LEFT)
                .roomWidth(PageColumn.TEXT_WIDTH)
                .build();
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.line.layOut(font, top + 1);
        return 12;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        this.line.draw(canvas, font);
        int ruleTop = this.getTop() + 11;
        canvas.fill(this.getLeft(), ruleTop, this.getLeft() + this.getWidth(), ruleTop + 1, PageInks.FAINT);
    }

    /**
     * Returns a hit only within the heading's text row.
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        return this.line.hitTestAt(pageX, pageY);
    }

}
