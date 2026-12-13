package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A fixed-height row with one fitted line in secondary ink and vertical padding. For nonempty text, a hit in the
 * text line narrates the full text and shows it on hover only when the displayed text is shortened.
 */
@ClientSide
public final class PageNoteRowNode extends PageNode {

    private static final int HEIGHT = 15;
    private static final int AIR = 3;

    private final PageTextLineNode line;

    public PageNoteRowNode(@Nonnull Component text) {
        super(PageColumn.LEFT, PageColumn.ROW_CONTENT_RIGHT - PageColumn.LEFT);
        this.line = PageTextLineNode.builder()
                .text(text)
                .ink(PageInks.SECONDARY)
                .left(PageColumn.TEXT_LEFT)
                .roomWidth(PageColumn.ROW_CONTENT_RIGHT - PageColumn.TEXT_LEFT)
                .build();
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.line.layOut(font, top + AIR);
        return HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        this.line.draw(canvas, font);
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        return this.line.hitTestAt(pageX, pageY);
    }

}
