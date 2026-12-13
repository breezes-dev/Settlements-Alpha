package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A two-line header: an item icon, a bold line beside its top, and a secondary line beneath it, each fitted to the
 * room beside the icon. The header is always two lines tall, even when the second line is empty.
 * <p>
 * A hit anywhere in the header narrates the supplied narration. A shortened line also shows its full text on hover.
 */
@ClientSide
public final class PageActionHeaderNode extends PageNode {

    private static final int HEIGHT = 18;

    private static final int TEXT_LEFT = 24;
    private static final int ICON_TOP_OFFSET = 1;
    private static final int SECOND_LINE_TOP_OFFSET = PageTextBlock.ROW_HEIGHT;

    private final PageItemIconNode icon;
    private final PageTextLineNode firstLine;
    private final PageTextLineNode secondLine;

    /**
     * @param icon       a nonempty stack that must remain unchanged while this node uses it
     * @param firstLine  the bold line
     * @param secondLine the secondary line, which may be empty
     * @param narration  what a hit anywhere in the header narrates
     * @throws IllegalArgumentException if the icon is empty
     */
    @Builder
    private PageActionHeaderNode(@Nonnull ItemStack icon, @Nonnull Component firstLine,
                                 @Nonnull Component secondLine, @Nonnull Component narration) {
        super(PageColumn.LEFT, PageColumn.ROW_CONTENT_RIGHT - PageColumn.LEFT);
        Validate.notNull(narration, "A header needs its narration");
        this.icon = new PageItemIconNode(icon, PageColumn.LEFT);
        this.firstLine = lineOf(firstLine, PageInks.PRIMARY, true, narration);
        this.secondLine = lineOf(secondLine, PageInks.SECONDARY, false, narration);
        this.setHit(PageHit.builder().narration(narration).build());
    }

    private static PageTextLineNode lineOf(Component text, int ink, boolean bold, Component narration) {
        return PageTextLineNode.builder()
                .text(text)
                .ink(ink)
                .bold(bold)
                .left(TEXT_LEFT)
                .roomWidth(PageColumn.ROW_CONTENT_RIGHT - TEXT_LEFT)
                .narration(narration)
                .build();
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.icon.layOut(font, top + ICON_TOP_OFFSET);
        this.firstLine.layOut(font, top);
        this.secondLine.layOut(font, top + SECOND_LINE_TOP_OFFSET);
        return HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        this.icon.draw(canvas, font);
        this.firstLine.draw(canvas, font);
        this.secondLine.draw(canvas, font);
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        PageHit lineHit = this.firstLine.hitTestAt(pageX, pageY);
        if (lineHit == null) {
            lineHit = this.secondLine.hitTestAt(pageX, pageY);
        }
        return lineHit != null ? lineHit : super.hitTestAt(pageX, pageY);
    }

}
