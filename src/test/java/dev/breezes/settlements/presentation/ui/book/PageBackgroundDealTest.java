package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageGrounds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;

class PageBackgroundDealTest {

    @Test
    void everyPoolBackground_isOnePageInSize() throws IOException {
        for (int number = 1; number <= PageBackgroundDeal.POOL_SIZE; number++) {
            // Act
            BufferedImage texture = readShippedTexture(number);

            // Assert: a texture of any other size is stretched over the page, so its pixels miss the page's pixels
            assertEquals(BookPage.WIDTH, texture.getWidth(), "book_page_" + number);
            assertEquals(BookPage.HEIGHT, texture.getHeight(), "book_page_" + number);
        }
    }

    @Test
    void everyPoolBackground_neverDarkensARightPagesReadingFieldBelowTheFloor() throws IOException {
        // Arrange: every background is drawn as a right page, with its gutter on the left
        int fieldLeft = BookPage.READING_FIELD_GUTTER_INSET;
        int fieldRight = BookPage.WIDTH - BookPage.READING_FIELD_EDGE_INSET;
        int fieldTop = BookPage.READING_FIELD_EDGE_INSET;
        int fieldBottom = BookPage.HEIGHT - BookPage.READING_FIELD_EDGE_INSET;

        for (int number = 1; number <= PageBackgroundDeal.POOL_SIZE; number++) {
            // Act
            BufferedImage texture = readShippedTexture(number);

            // Assert: a hand edit darkened text's ground below the contrast every ink is measured against, or left
            // a translucent pixel that lets the darker surface beneath show through, or a background was drawn as a
            // left page, with its gutter shading on the right
            for (int y = fieldTop; y < fieldBottom; y++) {
                for (int x = fieldLeft; x < fieldRight; x++) {
                    int pixel = texture.getRGB(x, y);
                    if (!isNoDarkerInAnyChannel(pixel, PageGrounds.READING_FLOOR)) {
                        fail(String.format("book_page_%d: pixel %08X at (%d, %d) is below the floor %08X",
                                number, pixel, x, y, PageGrounds.READING_FLOOR));
                    }
                }
            }
        }
    }

    @Test
    void noBackgroundShipsPastThePoolSize() throws IOException {
        // Act
        try (InputStream stream = openShippedTexture(PageBackgroundDeal.POOL_SIZE + 1)) {
            // Assert: a background was added without raising the pool size, so no page is ever dealt it
            assertNull(stream, "A background ships past the pool size");
        }
    }

    private static BufferedImage readShippedTexture(int number) throws IOException {
        try (InputStream stream = openShippedTexture(number)) {
            assertNotNull(stream, "No texture shipped for book_page_" + number);
            return ImageIO.read(stream);
        }
    }

    private static InputStream openShippedTexture(int number) {
        ResourceLocation location = PageBackgroundDeal.textureLocation(number);
        return PageBackgroundDealTest.class.getResourceAsStream(
                "/assets/" + location.getNamespace() + "/" + location.getPath());
    }

    /**
     * Whether every channel of an ARGB color, alpha included, is at least the floor's.
     */
    private static boolean isNoDarkerInAnyChannel(int color, int floor) {
        for (int shift = 0; shift <= 24; shift += 8) {
            if ((color >>> shift & 0xFF) < (floor >>> shift & 0xFF)) {
                return false;
            }
        }
        return true;
    }

}
