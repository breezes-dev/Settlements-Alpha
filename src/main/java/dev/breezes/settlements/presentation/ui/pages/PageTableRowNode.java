package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A row with an item icon, a name, and optional time, status mark, and second text. Its height depends only on its
 * content.
 */
@ClientSide
public final class PageTableRowNode extends PageNode {

    private final PageItemIconNode icon;
    private final Component name;
    private final boolean bold;
    private final int nameInk;

    @Nullable
    private final Component time;

    @Nullable
    private final PageStatusMark mark;

    private final int secondTextInk;

    /**
     * The text to wrap and clamp, or null when the clamped form is absent.
     */
    @Nullable
    private final Component clampedSecondText;

    /**
     * The name to shorten first, or null when the one-line form is absent.
     */
    @Nullable
    private final String nameInSecondText;

    @Nullable
    private final Function<String, Component> secondTextAroundName;

    private final PageHit narrationHit;

    /**
     * The full second text, or null when the row has none.
     */
    @Nullable
    private final Component fullSecondText;

    /**
     * The positions and dimensions of the row's content, or null before layout.
     */
    @Nullable
    private PageTableRowLayout layout;

    /**
     * The fitted name, or null before layout.
     */
    @Nullable
    private Component drawnName;

    /**
     * The fitted lines of the second text, empty before layout or when there is no second text.
     */
    private List<Component> drawnSecondTextLines = List.of();

    /**
     * The hit over the mark and the time, or null when the row has no status words.
     */
    @Nullable
    private final PageHit statusHit;

    /**
     * The hit for a shortened name, or null before layout or when the name fits in full.
     */
    @Nullable
    private PageHit cutNameHit;

    /**
     * The hit for shortened second text, or null before layout, when the text fits in full, or when it is absent.
     */
    @Nullable
    private PageHit cutSecondTextHit;

    /**
     * Creates a row with optional second text in one of two forms. Empty second text is treated as absent.
     *
     * @param icon                 a nonempty stack that must remain unchanged while this node uses it
     * @param bold                 whether to draw the name in bold, with a regular-weight ellipsis when shortened
     * @param nameInk              an opaque ARGB color for the name
     * @param time                 the right-aligned time, or null when absent
     * @param mark                 the status mark to the left of the time and aligned to the first line's top, or null
     *                             when absent. A mark requires a time and status text.
     * @param statusHoverText      the status text to show over the mark and time, or null. Supply only with a time.
     * @param secondTextInk        an opaque ARGB color for the second text when either form is supplied
     * @param clampedSecondText    text to wrap to at most two lines, or null when the clamped form is absent
     * @param nameInSecondText     the name to shorten first, or null when the one-line form is absent
     * @param secondTextAroundName a function that places the supplied name text within fixed surrounding text in the
     *                             language's order. Supply it with nameInSecondText, or leave both null.
     * @throws IllegalArgumentException if the icon is empty, a mark or status text is supplied without a time, a mark
     *                                  is supplied without status text, both second-text forms are supplied, exactly
     *                                  one of nameInSecondText and secondTextAroundName is supplied, or a required
     *                                  color is not opaque
     * @throws NullPointerException if the icon or name is null
     */
    @Builder
    private PageTableRowNode(@Nonnull ItemStack icon,
                             @Nonnull Component name,
                             boolean bold,
                             int nameInk,
                             @Nullable Component time,
                             @Nullable PageStatusMark mark,
                             @Nullable Component statusHoverText,
                             int secondTextInk,
                             @Nullable Component clampedSecondText,
                             @Nullable String nameInSecondText,
                             @Nullable Function<String, Component> secondTextAroundName) {
        super(PageTableRowLayout.ICON_LEFT, PageColumn.ROW_CONTENT_RIGHT - PageTableRowLayout.ICON_LEFT);
        Validate.notNull(name, "A table row needs its name");
        Validate.isTrue(nameInk >>> 24 == 0xFF, "nameInk must be an opaque ARGB color, was %08X", nameInk);
        Validate.isTrue(time != null || (mark == null && statusHoverText == null),
                "A mark or status words need a time beside them");
        Validate.isTrue(mark == null || statusHoverText != null, "A mark needs status words that say what it means");
        Validate.isTrue((nameInSecondText == null) == (secondTextAroundName == null),
                "A one-line second text needs both its name and the function that builds the line");
        Validate.isTrue(clampedSecondText == null || nameInSecondText == null,
                "A row takes one form of second text, not both");
        boolean hasSecondText = clampedSecondText != null || nameInSecondText != null;
        Validate.isTrue(!hasSecondText || secondTextInk >>> 24 == 0xFF,
                "secondTextInk must be an opaque ARGB color, was %08X", secondTextInk);

        this.icon = new PageItemIconNode(icon, PageTableRowLayout.ICON_LEFT);
        this.name = name;
        this.bold = bold;
        this.nameInk = nameInk;
        this.time = time;
        this.mark = mark;
        this.secondTextInk = secondTextInk;
        this.clampedSecondText = clampedSecondText;
        this.nameInSecondText = nameInSecondText;
        this.secondTextAroundName = secondTextAroundName;

        Component fullSecond = null;
        if (clampedSecondText != null) {
            fullSecond = clampedSecondText;
        } else if (nameInSecondText != null) {
            fullSecond = secondTextAroundName.apply(nameInSecondText);
        }
        this.fullSecondText = fullSecond != null && !fullSecond.getString().isEmpty() ? fullSecond : null;

        Component narration = null;
        for (Component part : new Component[]{time, name, statusHoverText, this.fullSecondText}) {
            if (part != null) {
                narration = narration == null ? part : CommonComponents.joinForNarration(narration, part);
            }
        }
        this.narrationHit = PageHit.builder().narration(narration).build();
        this.statusHit = statusHoverText == null
                ? null
                : PageHit.builder().hoverText(statusHoverText).narration(narration).build();
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        List<Component> secondLines = this.fitSecondText(font);
        PageTableRowLayout laidOut = PageTableRowLayout.builder()
                .secondTextLineCount(secondLines.size())
                .hasTime(this.time != null)
                .timeWidth(this.time == null ? 0 : font.width(this.time))
                .hasMark(this.mark != null)
                .build();
        this.layout = laidOut;
        this.drawnSecondTextLines = secondLines;

        String fullName = this.name.getString();
        this.drawnName = this.bold
                ? BoldLineFitting.fitToRoom(fullName, laidOut.nameRoom(), font)
                : Component.literal(OneLineFitting.fitToRoom(fullName, laidOut.nameRoom(), font::width));
        boolean nameCut = !this.drawnName.getString().equals(fullName);
        this.cutNameHit = nameCut
                ? PageHit.builder().hoverText(this.name).narration(this.narrationHit.narration()).build()
                : null;

        this.setHit(this.narrationHit);
        this.icon.layOut(font, top + laidOut.iconTop());
        return laidOut.height();
    }

    /**
     * Fits the second text and updates the hover hit for shortened text.
     *
     * @return the fitted lines, or an empty list when there is no second text
     */
    private List<Component> fitSecondText(Font font) {
        this.cutSecondTextHit = null;
        if (this.fullSecondText == null) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        boolean cut;
        if (this.clampedSecondText != null) {
            PageLineBreaking.ClampedLines clamped = PageLineBreaking.clampToLines(
                    this.clampedSecondText.getString(), PageTableRowLayout.SECOND_TEXT_ROOM,
                    PageTableRowLayout.MAXIMUM_SECOND_TEXT_LINES, font::width);
            for (String line : clamped.lines()) {
                lines.add(Component.literal(line));
            }
            cut = clamped.cut();
        } else {
            String fullLine = this.fullSecondText.getString();
            String drawnLine = OneLineFitting.fitToRoomCuttingNameFirst(this.nameInSecondText,
                    nameText -> this.secondTextAroundName.apply(nameText).getString(),
                    PageTableRowLayout.SECOND_TEXT_ROOM, font::width);
            lines.add(Component.literal(drawnLine));
            cut = !drawnLine.equals(fullLine);
        }
        if (cut) {
            this.cutSecondTextHit = PageHit.builder()
                    .hoverText(this.fullSecondText)
                    .narration(this.narrationHit.narration())
                    .build();
        }
        return lines;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        PageTableRowLayout laidOut = this.requireLaidOut();
        this.icon.draw(canvas, font);
        int firstLineTop = this.getTop() + laidOut.firstLineTop();
        canvas.drawString(font, this.drawnName, PageTableRowLayout.NAME_LEFT, firstLineTop, this.nameInk, false);
        if (this.time != null) {
            canvas.drawString(font, this.time, laidOut.timeLeft(), firstLineTop, PageInks.SECONDARY, false);
        }
        if (this.mark != null) {
            canvas.blitSprite(this.mark.getSprite(), laidOut.statusLeft(), firstLineTop, PageStatusMark.SIZE,
                    PageStatusMark.SIZE);
        }
        for (int line = 0; line < this.drawnSecondTextLines.size(); line++) {
            canvas.drawString(font, this.drawnSecondTextLines.get(line), PageTableRowLayout.NAME_LEFT,
                    this.getTop() + laidOut.secondTextTop() + line * PageTextBlock.ROW_HEIGHT, this.secondTextInk,
                    false);
        }
    }

    /**
     * Returns the row's hit at the given page pixel. Every hit narrates the time, name, status text, and second text
     * in that order when present. Status text appears on hover over the time and mark. Hovering in the name or
     * second-text area reveals that text in full only if it was shortened. The rest of the row offers narration alone.
     *
     * @return the hit, or null before layout or outside the row
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        PageTableRowLayout laidOut = this.layout;
        if (laidOut == null || !this.contains(pageX, pageY)) {
            return null;
        }
        int firstLineTop = this.getTop() + laidOut.firstLineTop();
        boolean onFirstLine = pageY >= firstLineTop && pageY < firstLineTop + PageTextBlock.ROW_HEIGHT;
        if (onFirstLine && this.statusHit != null && pageX >= laidOut.statusLeft()) {
            return this.statusHit;
        }
        if (onFirstLine && this.cutNameHit != null && pageX >= PageTableRowLayout.NAME_LEFT
                && pageX < PageTableRowLayout.NAME_LEFT + laidOut.nameRoom()) {
            return this.cutNameHit;
        }
        int secondTextTop = this.getTop() + laidOut.secondTextTop();
        if (this.cutSecondTextHit != null && pageX >= PageTableRowLayout.NAME_LEFT && pageY >= secondTextTop
                && pageY < secondTextTop + this.drawnSecondTextLines.size() * PageTextBlock.ROW_HEIGHT) {
            return this.cutSecondTextHit;
        }
        return super.hitTestAt(pageX, pageY);
    }

    private PageTableRowLayout requireLaidOut() {
        // A direct check avoids allocating an empty varargs array when the node is already laid out
        if (this.layout == null) {
            throw new IllegalStateException("The table row node is not laid out");
        }
        return this.layout;
    }

}
