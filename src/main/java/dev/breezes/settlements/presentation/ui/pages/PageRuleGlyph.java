package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;

/**
 * GUI glyphs for centered rules.
 */
@ClientSide
@Getter
public enum PageRuleGlyph {

    SUN("sun"),
    MOON("moon"),
    HAMMER("hammer"),
    BELL("bell"),
    FLOWER("flower"),
    HOUSE("house"),
    QUILL("quill");

    /**
     * The sprite's side in page pixels.
     */
    public static final int SIZE = 8;

    /**
     * The sprite's name under the book's day sprites, without a file extension.
     */
    private final String spriteName;

    private final ResourceLocation sprite;

    PageRuleGlyph(String spriteName) {
        this.spriteName = spriteName;
        this.sprite = ResourceLocationUtil.mod("book/day/" + spriteName);
    }

}
