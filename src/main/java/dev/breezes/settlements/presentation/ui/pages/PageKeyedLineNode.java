package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A single row with separate space for a key and its value. A hit over either nonempty segment narrates the pair.
 * Each shortened segment shows its own full text on hover.
 * <p>
 * An empty value leaves just the key to draw and narrate. A row given hover text shows it over either segment, in
 * place of the shortened text, and narrates it after the pair.
 */
@ClientSide
public final class PageKeyedLineNode extends PageNode {

    private static final int KEY_LEFT = PageColumn.TEXT_LEFT;
    private static final int KEY_ROOM_WIDTH = 55;
    private static final int VALUE_LEFT = 64;
    private static final int VALUE_ROOM_WIDTH = 94;

    private final PageTextLineNode keyLine;
    private final PageTextLineNode valueLine;

    public PageKeyedLineNode(@Nonnull Component key, @Nonnull Component value) {
        this(key, value, null);
    }

    /**
     * @param hoverText the hover text for either nonempty segment, or null to show a shortened segment's full text
     */
    public PageKeyedLineNode(@Nonnull Component key, @Nonnull Component value, @Nullable Component hoverText) {
        super(KEY_LEFT, VALUE_LEFT + VALUE_ROOM_WIDTH - KEY_LEFT);
        Validate.notNull(key, "A keyed line needs its key");
        Validate.notNull(value, "A keyed line needs its value, which may be empty");
        Component narration = key;
        if (!value.getString().isEmpty()) {
            narration = CommonComponents.optionNameValue(key, value);
        }
        if (hoverText != null) {
            narration = CommonComponents.joinForNarration(narration, hoverText);
        }
        this.keyLine = PageTextLineNode.builder()
                .text(key)
                .ink(PageInks.SECONDARY)
                .left(KEY_LEFT)
                .roomWidth(KEY_ROOM_WIDTH)
                .narration(narration)
                .hoverText(hoverText)
                .build();
        this.valueLine = PageTextLineNode.builder()
                .text(value)
                .ink(PageInks.PRIMARY)
                .left(VALUE_LEFT)
                .roomWidth(VALUE_ROOM_WIDTH)
                .narration(narration)
                .hoverText(hoverText)
                .build();
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.keyLine.layOut(font, top);
        this.valueLine.layOut(font, top);
        return PageTextBlock.ROW_HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        this.keyLine.draw(canvas, font);
        this.valueLine.draw(canvas, font);
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        PageHit keyHit = this.keyLine.hitTestAt(pageX, pageY);
        if (keyHit != null) {
            return keyHit;
        }
        return this.valueLine.hitTestAt(pageX, pageY);
    }

}
