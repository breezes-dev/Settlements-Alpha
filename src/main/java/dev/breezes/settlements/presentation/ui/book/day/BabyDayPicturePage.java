package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.presentation.ui.book.BookDecorationTable;
import dev.breezes.settlements.presentation.ui.book.BookPage;
import dev.breezes.settlements.presentation.ui.book.PageBackgroundDeal;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageDecorationSlot;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The full-page illustration in a baby's Day spread.
 * Its picture follows the client level's time of day, and the page has no heading, hit targets, or wheel handling.
 */
@ClientSide
public final class BabyDayPicturePage implements BookPage {

    private final ResourceLocation backgroundTexture;
    private final PageSide side;

    /**
     * The sprite shown by the last draw. Null before the first draw or after a draw without a client level.
     */
    @Nullable
    private ResourceLocation shownPicture;

    /**
     * @param backgroundTexture the page's paper, as the background deal deals it
     * @param side              which side of the gutter the page lies on
     */
    public BabyDayPicturePage(@Nonnull ResourceLocation backgroundTexture, @Nonnull PageSide side) {
        this.backgroundTexture = backgroundTexture;
        this.side = side;
    }

    /**
     * Draws the paper, with the picture only while a client level is loaded.
     */
    @Override
    public void draw(@Nonnull PageCanvas canvas) {
        PageBackgroundDeal.drawBackground(canvas, this.backgroundTexture, this.side);
        ResourceLocation picture = this.pictureForCurrentTime();
        if (picture != null) {
            PageDecorationSlot slot = PageDecorationSlot.FULL_PAGE;
            canvas.blitSprite(picture, slot.getLeft(), slot.getTop(), slot.getWidth(), slot.getHeight());
        }
        this.shownPicture = picture;
    }

    /**
     * Returns whether a client level is loaded and the last draw showed a different drawing or none. With a level
     * loaded, this is true before the first draw. The check allocates nothing.
     */
    @Override
    public boolean needsRedraw() {
        ResourceLocation current = this.pictureForCurrentTime();
        // Sprite instances are reused so identity comparison detects a drawing change
        return current != null && current != this.shownPicture;
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        return null;
    }

    @Override
    public boolean scrollAt(int pageX, int pageY, double wheelAmount) {
        return false;
    }

    /**
     * The sprite for the client level's time of day, or null while the client has no level.
     */
    @Nullable
    private ResourceLocation pictureForCurrentTime() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        return BookDecorationTable.babyFullPagePictureAt(level.getDayTime());
    }

}
