package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * A vanilla GUI item icon with no hit target or narration.
 */
@ClientSide
public final class PageItemIconNode extends PageNode {

    public static final int SIZE = 16;

    private final ItemStack stack;

    /**
     * @param stack a nonempty stack that must remain unchanged while this node uses it
     * @param left  the page x-coordinate of the icon's left edge
     * @throws IllegalArgumentException if the stack is empty
     */
    public PageItemIconNode(@Nonnull ItemStack stack, int left) {
        super(left, SIZE);
        Validate.isTrue(!stack.isEmpty(), "An item icon needs a non-empty stack");
        this.stack = stack;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        return SIZE;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        canvas.renderItem(this.stack, this.getLeft(), this.getTop());
    }

}
