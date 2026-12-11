package dev.breezes.settlements.presentation.ui.pages;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A page title that uses double-size text when it fits the content column and a fitted regular-size line otherwise.
 * Both sizes reserve the same height so content below the title keeps its position.
 */
@ClientSide
public final class PageTitleNode extends PageNode {

    private static final int DOUBLE_SIZE_SCALE = 2;

    private final Component text;

    private final PageTextLineNode regularSizeLine;

    private boolean doubleSize;

    /**
     * The text prepared for scaled drawing, or null until the first double-size layout.
     */
    @Nullable
    private String doubleSizeText;

    public PageTitleNode(@Nonnull Component text) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        Validate.notNull(text, "A title needs its text");
        this.text = text;
        this.regularSizeLine = PageTextLineNode.builder()
                .text(text)
                .ink(PageInks.PRIMARY)
                .left(PageColumn.LEFT)
                .roomWidth(PageColumn.WIDTH)
                .build();
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        String fullText = this.text.getString();
        this.doubleSize = DOUBLE_SIZE_SCALE * font.width(fullText) <= this.getWidth();
        int height = DOUBLE_SIZE_SCALE * PageTextBlock.ROW_HEIGHT;
        if (!this.doubleSize) {
            // Shift the fallback by one unscaled baseline offset to align it with the double-size title's baseline
            this.regularSizeLine.layOut(font, top + 7);
            return height;
        }
        this.doubleSizeText = fullText;
        if (!fullText.isEmpty()) {
            this.setHit(PageHit.builder().narration(this.text).build());
        }
        return height;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        if (!this.doubleSize) {
            this.regularSizeLine.draw(canvas, font);
            return;
        }
        PoseStack pose = canvas.pose();
        pose.pushPose();
        pose.translate(this.getLeft(), this.getTop(), 0.0F);
        pose.scale(DOUBLE_SIZE_SCALE, DOUBLE_SIZE_SCALE, 1.0F);
        canvas.drawString(font, this.doubleSizeText, 0, 0, PageInks.PRIMARY, false);
        pose.popPose();
    }

    /**
     * A hit on the title provides the full text for narration in either size.
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (!this.doubleSize) {
            return this.regularSizeLine.hitTestAt(pageX, pageY);
        }
        return super.hitTestAt(pageX, pageY);
    }

}
