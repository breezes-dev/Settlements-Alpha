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
 * A row of an item icon, a label, and a value after it. It reserves icon space even when the icon is unknown and gives
 * the label priority over the value when fitting the row. A hit anywhere in the row narrates its full text and shows
 * it on hover only if shortened.
 */
@ClientSide
public final class PageIconRowNode extends PageNode {

    public static final int HEIGHT = 18;

    private static final int LABEL_LEFT = 24;
    private static final int LABEL_TOP_OFFSET = 5;
    private static final int LABEL_AND_VALUE_ROOM_WIDTH = 133;

    /**
     * The row's icon, or null while it is unknown.
     */
    @Nullable
    private final PageItemIconNode icon;

    private final Component label;

    /**
     * The value text, or null while the value is unknown.
     */
    @Nullable
    private final Component value;

    private final int valueInk;
    private final Component fullText;

    /**
     * The fitted label, or null before layout.
     */
    @Nullable
    private String drawnLabel;

    /**
     * The fitted value text, or null before layout or while the value is unknown.
     */
    @Nullable
    private String drawnValue;

    /**
     * The page x-coordinate where the value starts. Zero before layout or when the value is unknown.
     */
    private int valueLeft;

    /**
     * @param icon     a nonempty stack that must remain unchanged while this node uses it, or null while it is unknown
     * @param name     the row's name before localized label formatting
     * @param value    the value after the label, or null while it is unknown
     * @param valueInk the value's opaque ARGB color, such as one from {@link PageInks}; ignored without a value
     * @throws IllegalArgumentException if the icon stack is empty, or a value's ink is not opaque
     */
    @Builder
    private PageIconRowNode(@Nullable ItemStack icon,
                            @Nonnull Component name,
                            @Nullable Component value,
                            int valueInk) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        Validate.notNull(name, "An icon row needs its name");
        Validate.isTrue(value == null || valueInk >>> 24 == 0xFF, "valueInk must be an opaque ARGB color, was %08X",
                valueInk);
        PageItemIconNode iconNode = null;
        if (icon != null) {
            iconNode = new PageItemIconNode(icon, PageColumn.LEFT);
        }
        this.icon = iconNode;
        this.label = Component.translatable("ui.settlements.book.place.label", name);
        this.value = value;
        this.valueInk = valueInk;
        if (value == null) {
            this.fullText = this.label;
        } else {
            this.fullText = Component.empty().append(this.label).append(value);
        }
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        if (this.icon != null) {
            this.icon.layOut(font, top + 1);
        }
        String fullLabel = this.label.getString();
        this.drawnLabel = OneLineFitting.fitToRoom(fullLabel, LABEL_AND_VALUE_ROOM_WIDTH, font::width);
        boolean cut = !this.drawnLabel.equals(fullLabel);
        if (this.value != null) {
            // Measure the fitted label so the value starts immediately after the visible label
            this.valueLeft = LABEL_LEFT + font.width(this.drawnLabel);
            String fullValue = this.value.getString();
            this.drawnValue = OneLineFitting.fitToRoom(fullValue,
                    LABEL_LEFT + LABEL_AND_VALUE_ROOM_WIDTH - this.valueLeft, font::width);
            cut = cut || !this.drawnValue.equals(fullValue);
        }
        this.setHit(PageHit.builder()
                .hoverText(cut ? this.fullText : null)
                .narration(this.fullText)
                .build());
        return HEIGHT;
    }

    /**
     * Draws the row with plain text. The label uses secondary ink, and the value uses its own ink.
     */
    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        if (this.icon != null) {
            this.icon.draw(canvas, font);
        }
        int textTop = this.getTop() + LABEL_TOP_OFFSET;
        canvas.drawString(font, this.drawnLabel, LABEL_LEFT, textTop, PageInks.SECONDARY, false);
        if (this.drawnValue != null) {
            canvas.drawString(font, this.drawnValue, this.valueLeft, textTop, this.valueInk, false);
        }
    }

}
