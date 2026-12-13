package dev.breezes.settlements.presentation.ui.pages;

import lombok.Getter;
import net.minecraft.client.gui.Font;

import javax.annotation.Nonnull;

/**
 * A fixed-height node that answers its own distinct hit anywhere in its bounds and never measures text.
 */
final class TestRowNode extends PageNode {

    private final int height;

    @Getter
    private final PageHit ownHit = PageHit.builder().build();

    TestRowNode(int left, int width, int height) {
        super(left, width);
        this.height = height;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        this.setHit(this.ownHit);
        return this.height;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
    }

}
