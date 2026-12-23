package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * A fixed decoration area in page coordinates. A drawing must match the slot's dimensions so it can be drawn at
 * one sprite pixel per page pixel.
 */
@ClientSide
@Getter
@AllArgsConstructor
public enum PageDecorationSlot {

    GLYPH("glyph", 32, 32, 125, 5),
    FOOTER_MEDIUM("footer_medium", 152, 32, 5, 163),
    FULL_PAGE("full_page", 152, 190, 5, 5),
    DAY_TYPE("day_type", 152, 160, 5, 20),
    PETS_PICTURE("pets_picture", 152, 190, 5, 5);

    /**
     * The name of the slot's folder under the book's decoration sprites.
     */
    private final String folderName;
    private final int width;
    private final int height;

    /**
     * The page x-coordinate of the slot's left edge.
     */
    private final int left;

    /**
     * The page y-coordinate of the slot's top edge.
     */
    private final int top;

    /**
     * Constructs a GUI sprite ID for a drawing in this slot's folder.
     *
     * @param subject the sprite name relative to the slot's folder, without a file extension
     */
    public ResourceLocation spriteOf(@Nonnull String subject) {
        return ResourceLocationUtil.mod("book/deco/" + this.folderName + "/" + subject);
    }

}
