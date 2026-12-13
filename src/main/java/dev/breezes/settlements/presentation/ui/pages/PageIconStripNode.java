package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * A label in secondary ink, cut to fit the row, followed by the item icons that fit within the row content area. A
 * hit on the label shows and narrates the label's description, and a hit on a drawn icon shows and narrates its
 * entry's name.
 */
@ClientSide
public final class PageIconStripNode extends PageNode {

    /**
     * One icon in the strip.
     *
     * @param icon a nonempty stack that must remain unchanged while the strip uses it
     * @param name the icon's hover text and narration
     */
    public record Entry(ItemStack icon, Component name) {

        public Entry {
            Validate.isTrue(!icon.isEmpty(), "A strip entry needs a non-empty stack");
        }

    }

    private final Component label;
    private final PageHit labelHit;
    private final List<Entry> entries;
    private final List<PageHit> entryHits;

    /**
     * The fitted label, or null before layout.
     */
    @Nullable
    private String drawnLabel;

    /**
     * The fitted label's width, or zero before layout.
     */
    private int labelWidth;

    /**
     * The positions of the visible icons, or null before layout.
     */
    @Nullable
    private PageIconStripLayout layout;

    /**
     * @param labelSentence the label's hover text and narration
     */
    @Builder
    private PageIconStripNode(@Nonnull Component label, @Nonnull Component labelSentence,
                              @Nonnull List<Entry> entries) {
        super(PageColumn.LEFT, PageColumn.ROW_CONTENT_RIGHT - PageColumn.LEFT);
        Validate.notNull(label, "A strip needs its label");
        Validate.notNull(labelSentence, "A strip needs the sentence its label says");
        this.label = label;
        this.labelHit = PageHit.builder().hoverText(labelSentence).narration(labelSentence).build();
        this.entries = List.copyOf(entries);
        this.entryHits = this.entries.stream()
                .map(entry -> PageHit.builder().hoverText(entry.name()).narration(entry.name()).build())
                .toList();
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.drawnLabel = OneLineFitting.fitToRoom(this.label.getString(),
                PageColumn.ROW_CONTENT_RIGHT - PageIconStripLayout.LABEL_LEFT, font::width);
        this.labelWidth = font.width(this.drawnLabel);
        this.layout = PageIconStripLayout.of(this.labelWidth, this.entries.size());
        return PageIconStripLayout.HEIGHT;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        PageIconStripLayout laidOut = this.requireLaidOut();
        canvas.drawString(font, this.drawnLabel, PageIconStripLayout.LABEL_LEFT,
                this.getTop() + PageIconStripLayout.LABEL_TOP_OFFSET, PageInks.SECONDARY, false);
        for (int icon = 0; icon < laidOut.shownIconCount(); icon++) {
            canvas.renderItem(this.entries.get(icon).icon(), laidOut.iconLeft(icon), this.getTop());
        }
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        PageIconStripLayout laidOut = this.layout;
        if (laidOut == null || !this.contains(pageX, pageY)) {
            return null;
        }
        if (pageX >= PageIconStripLayout.LABEL_LEFT && pageX < PageIconStripLayout.LABEL_LEFT + this.labelWidth) {
            return this.labelHit;
        }
        int offsetFromFirstIcon = pageX - laidOut.firstIconLeft();
        if (offsetFromFirstIcon < 0) {
            return null;
        }
        int icon = offsetFromFirstIcon / PageIconStripLayout.PITCH;
        // An icon's hover text is available only within its own bounds
        if (icon >= laidOut.shownIconCount()
                || offsetFromFirstIcon % PageIconStripLayout.PITCH >= PageItemIconNode.SIZE) {
            return null;
        }
        return this.entryHits.get(icon);
    }

    private PageIconStripLayout requireLaidOut() {
        // A direct check avoids allocating an empty varargs array when the node is already laid out
        if (this.layout == null || this.drawnLabel == null) {
            throw new IllegalStateException("The icon strip node is not laid out");
        }
        return this.layout;
    }

}
