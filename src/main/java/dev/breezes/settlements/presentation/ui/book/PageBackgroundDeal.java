package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageGrounds;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The pool of page backgrounds the mod ships, numbered from 1, shuffled into one order to deal to pages.
 * <p>
 * Every background is a right page's paper: opaque, {@link BookPage#WIDTH} by {@link BookPage#HEIGHT} px, and shaded
 * toward a gutter along its left edge. Inside a right page's reading field, none of a shipped background's pixels is
 * darker than {@link PageGrounds#READING_FLOOR} in any channel. A resource pack can replace any background with its own
 * PNG, which nothing holds to that floor.
 */
@ClientSide
public final class PageBackgroundDeal {

    /**
     * How many backgrounds the pool holds. Every number from 1 to this one ships a background, and no other does.
     */
    static final int POOL_SIZE = 14;

    private final List<ResourceLocation> shuffledTextureLocations;
    private int nextDealIndex;

    /**
     * Shuffles the pool into the order this deal hands it out in.
     */
    public PageBackgroundDeal(@Nonnull Random random) {
        List<ResourceLocation> textureLocations = new ArrayList<>(POOL_SIZE);
        for (int number = 1; number <= POOL_SIZE; number++) {
            textureLocations.add(textureLocation(number));
        }
        Collections.shuffle(textureLocations, random);
        this.shuffledTextureLocations = textureLocations;
    }

    /**
     * Where the pool's background with the number ships, if the pool holds that number.
     */
    static ResourceLocation textureLocation(int number) {
        return ResourceLocationUtil.mod("textures/gui/book/book_page_" + number + ".png");
    }

    /**
     * Deals the next background in this deal's order, starting over from the first once every background has been
     * dealt.
     *
     * @return the background's texture
     */
    public ResourceLocation dealNextBackgroundTexture() {
        ResourceLocation textureLocation = this.shuffledTextureLocations.get(this.nextDealIndex);
        this.nextDealIndex = (this.nextDealIndex + 1) % this.shuffledTextureLocations.size();
        return textureLocation;
    }

    /**
     * Draws a background over the whole page. A left page draws it mirrored, so its gutter shading lies along that
     * page's gutter.
     *
     * @param backgroundTexture a background as the deal deals it
     * @param side              which side of the gutter the page lies on
     */
    public static void drawBackground(@Nonnull PageCanvas canvas,
                                      @Nonnull ResourceLocation backgroundTexture,
                                      @Nonnull PageSide side) {
        // A negative u width samples the texture leftward from its right edge, mirroring the paper texel for texel
        boolean mirrored = side == PageSide.LEFT;
        float u = mirrored ? BookPage.WIDTH : 0.0F;
        int uWidth = mirrored ? -BookPage.WIDTH : BookPage.WIDTH;
        canvas.blit(backgroundTexture, 0, 0, BookPage.WIDTH, BookPage.HEIGHT, u, 0.0F, uWidth, BookPage.HEIGHT,
                BookPage.WIDTH, BookPage.HEIGHT);
    }

}
