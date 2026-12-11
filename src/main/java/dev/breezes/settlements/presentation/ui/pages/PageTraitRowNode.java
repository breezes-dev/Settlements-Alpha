package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A trait row with an item icon, a single-line name, and pips for a known grade. A hit anywhere in the row narrates
 * the full name and any known grade, and the full name appears on hover when shortened.
 */
@ClientSide
public final class PageTraitRowNode extends PageNode {

    public static final int HEIGHT = PageTraitWellNode.SIZE;

    private static final int NAME_LEFT = 26;
    private static final int NAME_TOP_OFFSET = 5;
    private static final int NAME_ROOM_WIDTH = 105;
    private static final int PIPS_LEFT = 134;
    private static final int PIPS_TOP_OFFSET = 7;

    private final PageTraitWellNode well;

    /**
     * The pips for the grade, or null while the grade is unknown.
     */
    @Nullable
    private final PagePipsNode pips;

    private final Component name;
    private final Component narration;

    /**
     * The fitted name, or null before layout.
     */
    @Nullable
    private String drawnName;

    /**
     * @param iconStack  a nonempty stack that must remain unchanged while this node uses it
     * @param filledPips the grade, from zero to {@link PagePipsNode#PIP_COUNT}, inclusive
     */
    public PageTraitRowNode(@Nonnull ItemStack iconStack, @Nonnull Component name, int filledPips) {
        this(iconStack, name, new PagePipsNode(filledPips, PIPS_LEFT),
                Component.translatable("ui.settlements.book.narration.pips", name, filledPips));
    }

    private PageTraitRowNode(@Nonnull ItemStack iconStack,
                             @Nonnull Component name,
                             @Nullable PagePipsNode pips,
                             @Nonnull Component narration) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        Validate.notNull(name, "A trait row needs its name");
        this.well = new PageTraitWellNode(iconStack, PageColumn.LEFT);
        this.pips = pips;
        this.name = name;
        this.narration = narration;
    }

    /**
     * Creates a trait row for a grade that is still unknown.
     *
     * @param iconStack a nonempty stack that must remain unchanged while this node uses it
     * @param name      the trait's display name
     * @throws IllegalArgumentException if the item stack is empty
     */
    public static PageTraitRowNode withGradeNotYetKnown(@Nonnull ItemStack iconStack, @Nonnull Component name) {
        return new PageTraitRowNode(iconStack, name, null, name);
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.well.layOut(font, top);
        if (this.pips != null) {
            this.pips.layOut(font, top + PIPS_TOP_OFFSET);
        }
        String fullName = this.name.getString();
        this.drawnName = OneLineFitting.fitToRoom(fullName, NAME_ROOM_WIDTH, font::width);
        this.setHit(PageHit.builder()
                .hoverText(this.drawnName.equals(fullName) ? null : this.name)
                .narration(this.narration)
                .build());
        return HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        this.well.draw(canvas, font);
        canvas.drawString(font, this.drawnName, NAME_LEFT, this.getTop() + NAME_TOP_OFFSET, PageInks.PRIMARY, false);
        if (this.pips != null) {
            this.pips.draw(canvas, font);
        }
    }

}
