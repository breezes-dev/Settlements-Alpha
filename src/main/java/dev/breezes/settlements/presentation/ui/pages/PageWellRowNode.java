package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * A row of a framed square well beside one or two lines of text. The first line holds a label and an optional value
 * right-justified on it, and the second an optional detail across the full width. A lone first line sits at the
 * well's middle. The row's height includes the space that separates it from a row below.
 * <p>
 * A hit anywhere beside or on the well narrates the given narration and carries the given click. Its hover text gives
 * the label and the detail in full when they are cut, each on its own line, then the click hint. It has
 * none when there is nothing to give.
 */
@ClientSide
public final class PageWellRowNode extends PageNode {

    public static final int WELL_SIZE = 26;
    public static final int HEIGHT = 29;

    private static final int TEXT_LEFT = PageColumn.LEFT + WELL_SIZE + 4;
    private static final int LINE_ICON_GAP = 3;
    private static final int VALUE_GAP = 4;
    private static final int FIRST_LINE_DOWN = 4;
    private static final int DETAIL_LINE_DOWN = 14;
    private static final int LONE_LINE_DOWN = 9;

    /**
     * The well's own color at 65% opacity.
     */
    private static final int GHOST_WASH = 0xA6000000 | (PageGrounds.PAGE_PAPER_HIGH & 0x00FFFFFF);

    private final PageNode wellContent;
    private final boolean ghosted;
    private final Line label;

    @Nullable
    private final Line value;

    @Nullable
    private final Line detail;

    private final Component narration;

    @Nullable
    private final Component clickHint;

    @Nullable
    private final PageClick click;

    // Prepared at layout; the value and detail stay null on a row without them
    private Component drawnLabel = Component.empty();
    @Nullable
    private Component drawnValue;
    @Nullable
    private Component drawnDetail;
    private int valueLeft;

    /**
     * @param wellContent what the well frames, centered vertically in it at the node's own left edge
     * @param ghosted     whether the content is washed out with the well's color
     * @param label       the first line's text, cut to the room the value leaves it
     * @param value       the text right-justified on the first line, printed whole, or null for none
     * @param detail      the second line, or null for none
     * @param narration   what the narrator says for the row, the click hint included
     * @param clickHint   the hover text's last line, saying what a click does or why it does nothing, or null for none
     * @param click       what a click on the row does, or null when it does nothing
     */
    @Builder
    private PageWellRowNode(@Nonnull PageNode wellContent,
                            boolean ghosted,
                            @Nonnull Line label,
                            @Nullable Line value,
                            @Nullable Line detail,
                            @Nonnull Component narration,
                            @Nullable Component clickHint,
                            @Nullable PageClick click) {
        super(PageColumn.LEFT, PageColumn.ROW_CONTENT_RIGHT - PageColumn.LEFT);
        this.wellContent = Validate.notNull(wellContent, "A well row needs its well content");
        this.ghosted = ghosted;
        this.label = Validate.notNull(label, "A well row needs its label");
        this.value = value;
        this.detail = detail;
        this.narration = Validate.notNull(narration, "A well row needs its narration");
        this.clickHint = clickHint;
        this.click = click;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        // The content's height is known only once it is laid out
        this.wellContent.layOut(font, top);
        this.wellContent.layOut(font, top + (WELL_SIZE - this.wellContent.getHeight()) / 2);

        List<String> hoverLines = new ArrayList<>(3);
        int labelRight = PageColumn.ROW_CONTENT_RIGHT;
        if (this.value != null) {
            String text = this.value.text().getString();
            this.valueLeft = PageColumn.ROW_CONTENT_RIGHT + 1 - this.value.iconRoom() - font.width(text);
            this.drawnValue = Component.literal(text);
            labelRight = this.valueLeft - VALUE_GAP;
        }
        this.drawnLabel = fitLine(this.label, labelRight + 1 - TEXT_LEFT, font::width, hoverLines);
        if (this.detail != null) {
            this.drawnDetail = fitLine(this.detail, PageColumn.ROW_CONTENT_RIGHT + 1 - TEXT_LEFT, font::width,
                    hoverLines);
        }
        if (this.clickHint != null) {
            hoverLines.add(this.clickHint.getString());
        }

        this.setHit(PageHit.builder()
                .hoverText(hoverLines.isEmpty() ? null : Component.literal(String.join("\n", hoverLines)))
                .narration(this.narration)
                .click(this.click)
                .build());
        return HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        int top = this.getTop();
        PageTraitWellNode.drawFrame(canvas, this.getLeft(), top, WELL_SIZE);
        this.wellContent.draw(canvas, font);
        if (this.ghosted) {
            int left = this.wellContent.getLeft();
            int contentTop = this.wellContent.getTop();
            // The overlay type skips the depth test, which an item's own depth would otherwise win
            canvas.fill(RenderType.guiOverlay(), left, contentTop, left + this.wellContent.getWidth(),
                    contentTop + this.wellContent.getHeight(), GHOST_WASH);
        }

        int firstLineTop = top + (this.detail == null ? LONE_LINE_DOWN : FIRST_LINE_DOWN);
        drawLine(canvas, font, this.label, this.drawnLabel, TEXT_LEFT, firstLineTop);
        if (this.value != null) {
            drawLine(canvas, font, this.value, this.drawnValue, this.valueLeft, firstLineTop);
        }
        if (this.detail != null) {
            drawLine(canvas, font, this.detail, this.drawnDetail, TEXT_LEFT, top + DETAIL_LINE_DOWN);
        }
    }

    /**
     * Returns the row's hit anywhere but the space below the well.
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (pageY >= this.getTop() + WELL_SIZE) {
            return null;
        }
        return super.hitTestAt(pageX, pageY);
    }

    /**
     * @param hoverLines receives the line's full text when the printed one differs from it
     */
    private static Component fitLine(Line line,
                                     int lineRoom,
                                     ToIntFunction<String> widthOfText,
                                     List<String> hoverLines) {
        String fullText = line.text().getString();
        String printed = OneLineFitting.fitToRoom(fullText, lineRoom - line.iconRoom(), widthOfText);
        if (!printed.equals(fullText)) {
            hoverLines.add(fullText);
        }
        return Component.literal(printed);
    }

    private static void drawLine(PageCanvas canvas, Font font, Line line, Component printed, int left, int top) {
        if (line.icon() != null) {
            canvas.blitSprite(line.icon().getSprite(), left, top, line.icon().getWidth(), PageLineIcon.HEIGHT);
        }
        canvas.drawString(font, printed, left + line.iconRoom(), top, line.ink(), false);
    }

    /**
     * One run of text in a row.
     *
     * @param text the text in full
     * @param ink  an opaque ARGB color
     * @param icon the sprite standing before the text, or null for none
     */
    @Builder
    public record Line(Component text,
                       int ink,
                       @Nullable PageLineIcon icon) {

        private int iconRoom() {
            return this.icon == null ? 0 : this.icon.getWidth() + LINE_ICON_GAP;
        }

    }

}
