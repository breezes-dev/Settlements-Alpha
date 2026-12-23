package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The book's chapters in reading order, each with its own ribbon.
 */
@ClientSide
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public enum BookChapter {

    PERSONA("ui.settlements.book.chapter.persona", ResourceLocationUtil.mod("book/ribbon_quill")),
    TALENTS("ui.settlements.book.chapter.talents", ResourceLocationUtil.mod("book/ribbon_leaf")),
    DAY("ui.settlements.book.chapter.day", ResourceLocationUtil.mod("book/ribbon_sun")),
    GOODS("ui.settlements.book.chapter.goods", ResourceLocationUtil.mod("book/ribbon_basket")),
    PETS("ui.settlements.book.chapter.pets", ResourceLocationUtil.mod("book/ribbon_paw"));

    private static final int CHAPTER_COUNT = values().length;

    private final String nameKey;

    /**
     * The chapter's ribbon glyph as an 8x8 GUI sprite.
     */
    @Getter
    private final ResourceLocation glyphSprite;

    public Component getName() {
        return Component.translatable(this.nameKey);
    }

    /**
     * The left paper block's depth in GUI pixels while any spread of this chapter is open.
     */
    public int getPaperDepth() {
        return paperDepthAt(this.ordinal(), CHAPTER_COUNT);
    }

    /**
     * The left paper block's depth in GUI pixels at a chapter's position. Chapter depths are spaced evenly before
     * rounding, increase strictly in reading order, and leave at least one layer in each block.
     *
     * @param chapterIndex the zero-based chapter index, less than chapterCount
     * @param chapterCount the positive number of chapters, less than the number of paper layers
     */
    static int paperDepthAt(int chapterIndex, int chapterCount) {
        return Math.round((float) (BookFrames.PAPER_DEPTH * (chapterIndex + 1)) / (chapterCount + 1));
    }

}
