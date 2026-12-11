package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A section banner whose leather band starts at the column's left edge and fits its label on one line.
 * <p>
 * A nonempty label provides full narration within the fitted band's rectangle. The hit includes the full label
 * as hover text when shortened. An empty label provides no hit.
 */
@ClientSide
public final class PageBannerNode extends PageNode {

    private static final ResourceLocation BAND_SPRITE = ResourceLocationUtil.mod("book/banner");

    // Match the sprite height and fixed borders in banner.png.mcmeta
    private static final int HEIGHT = 14;
    private static final int CAP_WIDTH = 3;
    private static final int TAIL_WIDTH = 6;
    private static final int LABEL_ROOM_WIDTH = 142;
    private static final int LABEL_TOP_OFFSET = 3;

    private final Component label;

    /**
     * The fitted label, or null before layout.
     */
    @Nullable
    private String drawnLabel;

    /**
     * The fitted band width in page pixels, or zero before layout.
     */
    private int drawnWidth;

    public PageBannerNode(@Nonnull Component label) {
        super(PageColumn.LEFT, CAP_WIDTH + LABEL_ROOM_WIDTH + TAIL_WIDTH);
        Validate.notNull(label, "A banner needs its label");
        this.label = label;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        String fullLabel = this.label.getString();
        this.drawnLabel = OneLineFitting.fitToRoom(fullLabel, LABEL_ROOM_WIDTH, font::width);
        // Leave at least one pixel for the tiled middle so the sprite keeps both fixed borders at full width
        this.drawnWidth = CAP_WIDTH + Math.max(1, font.width(this.drawnLabel)) + TAIL_WIDTH;
        if (fullLabel.isEmpty()) {
            this.setHit(null);
        } else {
            this.setHit(PageHit.builder()
                    .hoverText(this.drawnLabel.equals(fullLabel) ? null : this.label)
                    .narration(this.label)
                    .build());
        }
        return HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        canvas.blitSprite(BAND_SPRITE, this.getLeft(), this.getTop(), this.drawnWidth, HEIGHT);
        canvas.drawString(font, this.drawnLabel, this.getLeft() + CAP_WIDTH, this.getTop() + LABEL_TOP_OFFSET,
                PageInks.BANNER_LABEL, false);
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (pageX >= this.getLeft() + this.drawnWidth) {
            return null;
        }
        return super.hitTestAt(pageX, pageY);
    }

}
