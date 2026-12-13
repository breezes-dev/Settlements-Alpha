package dev.breezes.settlements.presentation.ui.pages;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageDaySpritesTest {

    private static final String DAY_SPRITE_FOLDER = "book/day/";
    private static final String SHIPPED_DAY_SPRITES = "/assets/settlements/textures/gui/sprites/" + DAY_SPRITE_FOLDER;
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private static void checkIsSquarePngOfSize(ResourceLocation sprite, int size, List<String> problems)
            throws IOException {
        String resource = "/assets/" + sprite.getNamespace() + "/textures/gui/sprites/" + sprite.getPath() + ".png";
        try (InputStream stream = PageDaySpritesTest.class.getResourceAsStream(resource)) {
            if (stream == null) {
                problems.add(sprite + " is not shipped at " + resource);
                return;
            }
            byte[] bytes = stream.readAllBytes();
            if (bytes.length < PNG_SIGNATURE.length
                    || !Arrays.equals(Arrays.copyOf(bytes, PNG_SIGNATURE.length), PNG_SIGNATURE)) {
                problems.add(sprite + " is not a PNG");
                return;
            }
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image.getWidth() != size || image.getHeight() != size) {
                problems.add(sprite + " is " + image.getWidth() + "x" + image.getHeight() + ", not " + size + "x"
                        + size);
            }
        }
    }

    @Test
    void everyStatusMarkAndRuleGlyph_shipsAsAPngOfItsDeclaredSize() throws IOException {
        // Arrange
        List<String> problems = new ArrayList<>();

        // Act
        for (PageStatusMark mark : PageStatusMark.values()) {
            checkIsSquarePngOfSize(mark.getSprite(), PageStatusMark.SIZE, problems);
        }
        for (PageRuleGlyph glyph : PageRuleGlyph.values()) {
            checkIsSquarePngOfSize(glyph.getSprite(), PageRuleGlyph.SIZE, problems);
        }

        // Assert
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void everyShippedDaySprite_isNamedByAStatusMarkOrARuleGlyph() throws IOException, URISyntaxException {
        // Arrange
        URL spritesUrl = PageDaySpritesTest.class.getResource(SHIPPED_DAY_SPRITES);
        assertNotNull(spritesUrl, "No day sprites are on the test classpath at " + SHIPPED_DAY_SPRITES);
        Set<String> named = new TreeSet<>();
        for (PageStatusMark mark : PageStatusMark.values()) {
            named.add(mark.getSprite().getPath());
        }
        for (PageRuleGlyph glyph : PageRuleGlyph.values()) {
            named.add(glyph.getSprite().getPath());
        }

        // Act
        Set<String> shipped = new TreeSet<>();
        try (Stream<Path> files = Files.list(Path.of(spritesUrl.toURI()))) {
            files.forEach(path -> shipped.add(DAY_SPRITE_FOLDER + path.getFileName().toString().replace(".png", "")));
        }

        // Assert
        assertEquals(named, shipped);
    }

}
