package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A place row that reserves icon space even when the icon is unknown and gives the label priority over position text
 * when fitting the row. A hit anywhere in the row narrates its full text and shows it on hover only if shortened.
 */
@ClientSide
public final class PagePlaceRowNode extends PageNode {

    public static final int HEIGHT = 18;

    private static final int LABEL_LEFT = 24;
    private static final int LABEL_TOP_OFFSET = 5;
    private static final int LABEL_AND_COORDINATES_ROOM_WIDTH = 133;

    /**
     * The place's icon, or null while it is unknown.
     */
    @Nullable
    private final PageItemIconNode icon;

    private final Component label;

    /**
     * The coordinates or localized absence text, or null while the position is unknown.
     */
    @Nullable
    private final Component coordinates;

    private final int coordinatesInk;
    private final Component fullText;

    /**
     * The fitted label, or null before layout.
     */
    @Nullable
    private String drawnLabel;

    /**
     * The fitted position text, or null before layout or while the position is unknown.
     */
    @Nullable
    private String drawnCoordinates;

    /**
     * The page x-coordinate where the position text starts. Zero before layout or when the position is unknown.
     */
    private int coordinatesLeft;

    /**
     * @param iconStack a nonempty stack that must remain unchanged while this node uses it
     * @param placeName the place's name before localized label formatting
     * @param position  the place's position, or null to show the localized absence text
     */
    public PagePlaceRowNode(@Nonnull ItemStack iconStack, @Nonnull Component placeName, @Nullable BlockPos position) {
        this(Validate.notNull(iconStack, "A place row needs its icon"), placeName, coordinatesOf(position),
                position == null ? PageInks.SECONDARY : PageInks.PRIMARY);
    }

    private PagePlaceRowNode(@Nullable ItemStack iconStack,
                             @Nonnull Component placeName,
                             @Nullable Component coordinates,
                             int coordinatesInk) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        Validate.notNull(placeName, "A place row needs the place's name");
        PageItemIconNode iconNode = null;
        if (iconStack != null) {
            iconNode = new PageItemIconNode(iconStack, PageColumn.LEFT);
        }
        this.icon = iconNode;
        this.label = Component.translatable("ui.settlements.book.place.label", placeName);
        this.coordinates = coordinates;
        this.coordinatesInk = coordinatesInk;
        if (coordinates == null) {
            this.fullText = this.label;
        } else {
            this.fullText = Component.empty().append(this.label).append(coordinates);
        }
    }

    /**
     * Creates a place row for a position that is still unknown.
     *
     * @param iconStack a nonempty stack that must remain unchanged while this node uses it
     * @param placeName the place's name before localized label formatting
     * @throws IllegalArgumentException if the item stack is empty
     */
    public static PagePlaceRowNode withPositionNotYetKnown(@Nonnull ItemStack iconStack, @Nonnull Component placeName) {
        return new PagePlaceRowNode(Validate.notNull(iconStack, "A place row needs its icon"), placeName, null,
                PageInks.SECONDARY);
    }

    /**
     * Creates a row that shows only the label while the icon and position are unknown.
     *
     * @param placeName the place's name before localized label formatting
     */
    public static PagePlaceRowNode withIconAndPositionNotYetKnown(@Nonnull Component placeName) {
        return new PagePlaceRowNode(null, placeName, null, PageInks.SECONDARY);
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        if (this.icon != null) {
            this.icon.layOut(font, top + 1);
        }
        String fullLabel = this.label.getString();
        this.drawnLabel = OneLineFitting.fitToRoom(fullLabel, LABEL_AND_COORDINATES_ROOM_WIDTH, font::width);
        boolean cut = !this.drawnLabel.equals(fullLabel);
        if (this.coordinates != null) {
            // Measure the fitted label so the position text starts immediately after the visible label
            this.coordinatesLeft = LABEL_LEFT + font.width(this.drawnLabel);
            String fullCoordinates = this.coordinates.getString();
            this.drawnCoordinates = OneLineFitting.fitToRoom(fullCoordinates,
                    LABEL_LEFT + LABEL_AND_COORDINATES_ROOM_WIDTH - this.coordinatesLeft, font::width);
            cut = cut || !this.drawnCoordinates.equals(fullCoordinates);
        }
        this.setHit(PageHit.builder()
                .hoverText(cut ? this.fullText : null)
                .narration(this.fullText)
                .build());
        return HEIGHT;
    }

    /**
     * Draws the row with plain text in fixed inks. The label and absence text use secondary ink, and coordinates
     * use primary ink.
     */
    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        if (this.icon != null) {
            this.icon.draw(canvas, font);
        }
        int textTop = this.getTop() + LABEL_TOP_OFFSET;
        canvas.drawString(font, this.drawnLabel, LABEL_LEFT, textTop, PageInks.SECONDARY, false);
        if (this.drawnCoordinates != null) {
            canvas.drawString(font, this.drawnCoordinates, this.coordinatesLeft, textTop, this.coordinatesInk, false);
        }
    }

    private static Component coordinatesOf(@Nullable BlockPos position) {
        if (position == null) {
            return Component.translatable("ui.settlements.book.place.none");
        }
        return Component.literal(position.getX() + ", " + position.getY() + ", " + position.getZ());
    }

}
