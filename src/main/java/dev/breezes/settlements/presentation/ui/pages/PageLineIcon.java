package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;

/**
 * GUI sprites that stand before a line of text in place of a word.
 */
@ClientSide
@Getter
public enum PageLineIcon {

    HEART("heart", 7),
    PIN("pin", 5);

    /**
     * Every sprite's height in page pixels.
     */
    public static final int HEIGHT = 7;

    private final ResourceLocation sprite;

    /**
     * The sprite's width in page pixels.
     */
    private final int width;

    PageLineIcon(String spriteName, int width) {
        this.sprite = ResourceLocationUtil.mod("book/pets/" + spriteName);
        this.width = width;
    }

}
