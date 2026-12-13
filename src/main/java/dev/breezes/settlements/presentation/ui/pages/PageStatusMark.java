package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;

/**
 * GUI sprites for the status of a planned action or a run.
 */
@ClientSide
@Getter
public enum PageStatusMark {

    UPCOMING("mark_upcoming"),
    WAITING("mark_waiting"),
    UNDERWAY("mark_underway"),
    FINISHED("mark_finished"),
    STOPPED_EARLY("mark_stopped_early"),
    DID_NOT_HAPPEN("mark_did_not_happen");

    /**
     * The sprite's side in page pixels.
     */
    public static final int SIZE = 8;

    /**
     * The sprite's name under the book's day sprites, without a file extension.
     */
    private final String spriteName;

    private final ResourceLocation sprite;

    PageStatusMark(String spriteName) {
        this.spriteName = spriteName;
        this.sprite = ResourceLocationUtil.mod("book/day/" + spriteName);
    }

}
