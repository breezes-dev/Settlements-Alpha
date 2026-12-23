package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PageLineIconTest {

    @Test
    void everyLineIcon_shipsAsAnImageOfItsDeclaredSize() throws IOException {
        for (PageLineIcon icon : PageLineIcon.values()) {
            String resource = "/assets/" + icon.getSprite().getNamespace() + "/textures/gui/sprites/"
                    + icon.getSprite().getPath() + ".png";
            try (InputStream stream = PageLineIconTest.class.getResourceAsStream(resource)) {
                assertNotNull(stream, resource);
                BufferedImage image = ImageIO.read(stream);
                assertEquals(icon.getWidth(), image.getWidth(), resource);
                assertEquals(PageLineIcon.HEIGHT, image.getHeight(), resource);
            }
        }
    }

}
