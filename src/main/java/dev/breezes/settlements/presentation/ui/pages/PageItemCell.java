package dev.breezes.settlements.presentation.ui.pages;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import lombok.Singular;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * One cell of an item grid, with no position of its own. A cell with several items shows them in turn, one per cycle
 * step, and answers hits with the hit of the item it shows.
 *
 * @param answers      the cell's items, at least one, each with the hit the cell answers while that item shows
 * @param group        whether the cell stands for a group of items and carries the group mark, even when the group
 *                     holds one item
 * @param printedCount the count to print over the item, which may be 1, or null to print none
 * @param ghosted      whether the item is faded toward the paper
 */
@ClientSide
@Builder
public record PageItemCell(@Singular List<ItemAnswer> answers,
                           boolean group,
                           @Nullable Integer printedCount,
                           boolean ghosted) {

    /**
     * The largest count the cell prints. A larger count prints as this number.
     */
    public static final int LARGEST_PRINTED_COUNT = 999;

    /**
     * How far the item sits inside the cell's left and top edges.
     */
    private static final int ITEM_INSET = 1;

    /**
     * The z offset that lifts the count and the group mark above the item, as vanilla lifts its own count.
     */
    private static final float TEXT_DEPTH_OFFSET = 200.0F;

    // Sharing the group mark keeps drawing from rebuilding the same text
    private static final FormattedCharSequence GROUP_MARK = FormattedCharSequence.forward("#", Style.EMPTY);

    /**
     * @throws NullPointerException     if the answers or one of them is null
     * @throws IllegalArgumentException if there are no answers, an answer's item is empty, an ungrouped cell has more
     *                                  than one answer, the printed count is not positive, or a ghosted cell has a
     *                                  printed count
     */
    public PageItemCell {
        Validate.notNull(answers, "A cell needs its answers");
        answers = List.copyOf(answers);
        Validate.isTrue(!answers.isEmpty(), "A cell needs at least one item");
        Validate.isTrue(group || answers.size() == 1, "A cell with %d items must be a group", answers.size());
        if (printedCount != null) {
            Validate.isTrue(printedCount > 0, "A printed count must be positive, was %d", printedCount);
        }
        Validate.isTrue(!ghosted || printedCount == null, "A ghosted cell prints no count");
    }

    /**
     * Returns the text a count prints as: the count, or {@link #LARGEST_PRINTED_COUNT} for a larger one.
     *
     * @param count a positive count
     */
    static String countTextOf(int count) {
        return Integer.toString(Math.min(count, LARGEST_PRINTED_COUNT));
    }

    /**
     * Prepares and measures the cell's printed count. Returns null if the cell prints no count.
     *
     * @param font the font in which the count will be drawn
     */
    @Nullable
    LaidOutCount layOutCount(@Nonnull Font font) {
        if (this.printedCount == null) {
            return null;
        }
        String text = countTextOf(this.printedCount);
        // Isolated ASCII digits are already in visual order in either language direction
        return new LaidOutCount(FormattedCharSequence.forward(text, Style.EMPTY), font.width(text));
    }

    /**
     * Returns the position in a list of items that a cycle step shows. Every step maps into the list, negative ones
     * included, and consecutive steps show consecutive items, wrapping at the end.
     *
     * @param cycleStep the cycle step
     * @param itemCount the positive number of items
     */
    static int itemIndexAt(long cycleStep, int itemCount) {
        return Math.floorMod(cycleStep, itemCount);
    }

    /**
     * Returns whether the cell shows more than one item in turn.
     */
    public boolean cycles() {
        return this.answers.size() > 1;
    }

    /**
     * Returns the item the cell shows at the cycle step, paired with its hit.
     *
     * @param cycleStep any step, negative included
     */
    public ItemAnswer answerAt(long cycleStep) {
        return this.answers.get(itemIndexAt(cycleStep, this.answers.size()));
    }

    /**
     * Returns the item the cell shows at the cycle step.
     *
     * @param cycleStep any step, negative included
     */
    public ItemStack itemAt(long cycleStep) {
        return this.answerAt(cycleStep).item();
    }

    /**
     * Returns the hit the cell answers at the cycle step, which belongs to the item it shows then.
     *
     * @param cycleStep any step, negative included
     */
    public PageHit hitAt(long cycleStep) {
        return this.answerAt(cycleStep).hit();
    }

    /**
     * Draws the item shown at the cycle step at full opacity, then its decorations, then the group mark for a group,
     * in a cell whose top-left corner is at the page pixel. The mark's halo reaches 1 px above and left of the cell.
     * <p>
     * Allocates nothing in this mod's code.
     */
    public void drawItemAndMark(@Nonnull PageCanvas canvas,
                                @Nonnull Font font,
                                int cellLeft,
                                int cellTop,
                                long cycleStep) {
        ItemStack shown = this.itemAt(cycleStep);
        canvas.renderItem(shown, cellLeft + ITEM_INSET, cellTop + ITEM_INSET);
        canvas.renderItemBarAndDecorators(font, shown, cellLeft + ITEM_INSET, cellTop + ITEM_INSET);
        if (this.group) {
            drawOutlinedText(canvas, font, GROUP_MARK, cellLeft, cellTop);
        }
    }

    /**
     * Draws the printed count over the item and its decorations in a cell whose top-left corner is at the page pixel.
     * <p>
     * Allocates nothing in this mod's code.
     *
     * @param laidOutCount the count laid out for this cell using the drawing font's metrics
     */
    void drawCount(@Nonnull PageCanvas canvas,
                   @Nonnull Font font,
                   @Nonnull LaidOutCount laidOutCount,
                   int cellLeft,
                   int cellTop) {
        // The last ink column sits 3 px past the item's right edge, and the halo ends inside the cell's pitch
        drawOutlinedText(canvas, font, laidOutCount.text(), cellLeft + 21 - laidOutCount.width(), cellTop + 11);
    }

    /**
     * Draws the text in primary ink over a 1 px paper-high halo, above the item and its decorations.
     */
    private static void drawOutlinedText(@Nonnull PageCanvas canvas,
                                         @Nonnull Font font,
                                         @Nonnull FormattedCharSequence text,
                                         int textLeft,
                                         int textTop) {
        PoseStack pose = canvas.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, TEXT_DEPTH_OFFSET);
        font.drawInBatch8xOutline(text, textLeft, textTop, PageInks.PRIMARY,
                PageGrounds.PAGE_PAPER_HIGH, pose.last().pose(), canvas.bufferSource(), LightTexture.FULL_BRIGHT);
        pose.popPose();
        canvas.flush();
    }

    /**
     * A cell's printed count measured in the font used to draw it.
     */
    record LaidOutCount(FormattedCharSequence text, int width) {

    }

    /**
     * An item a cell shows and the hit the cell answers while it shows that item.
     *
     * @param item the nonempty stack, which must remain unchanged while the cell uses it; its own count is not printed
     */
    public record ItemAnswer(ItemStack item, PageHit hit) {

        /**
         * @throws NullPointerException     if the item or the hit is null
         * @throws IllegalArgumentException if the item is empty
         */
        public ItemAnswer {
            Validate.notNull(item, "An item answer needs its item");
            Validate.isTrue(!item.isEmpty(), "An item answer needs a non-empty item");
            Validate.notNull(hit, "An item answer needs its hit");
        }

    }

}
