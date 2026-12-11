package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageDecorationSlotTest {

    private static final String SHIPPED_DECORATIONS = "/assets/settlements/textures/gui/sprites/book/deco";

    @Test
    void everyShippedDecoration_matchesTheSizeOfTheSlotItsFolderNames() throws IOException, URISyntaxException {
        URL decorationsUrl = PageDecorationSlotTest.class.getResource(SHIPPED_DECORATIONS);
        assertNotNull(decorationsUrl, "No decorations are on the test classpath at " + SHIPPED_DECORATIONS);

        List<String> problems = findProblems(Path.of(decorationsUrl.toURI()));

        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void aDecorationOfTheWrongSize_isReported(@TempDir Path decorations) throws IOException {
        PageDecorationSlot slot = PageDecorationSlot.FOOTER_MEDIUM;
        writePng(decorations.resolve(slot.getFolderName()).resolve("tooWide.png"), slot.getWidth() + 1,
                slot.getHeight());

        List<String> problems = findProblems(decorations);

        assertEquals(1, problems.size(), problems.toString());
    }

    @Test
    void aDecorationInAFolderThatNamesNoSlot_isReported(@TempDir Path decorations) throws IOException {
        writePng(decorations.resolve("no_such_slot").resolve("anything.png"), 8, 8);

        List<String> problems = findProblems(decorations);

        assertEquals(1, problems.size(), problems.toString());
    }

    @Test
    void aDecorationBesideTheSlotFolders_isReported(@TempDir Path decorations) throws IOException {
        writePng(decorations.resolve("loose.png"), 8, 8);

        List<String> problems = findProblems(decorations);

        assertEquals(1, problems.size(), problems.toString());
    }

    @Test
    void aDecorationOfTheSlotsSize_isNotReported(@TempDir Path decorations) throws IOException {
        for (PageDecorationSlot slot : PageDecorationSlot.values()) {
            writePng(decorations.resolve(slot.getFolderName()).resolve("subject.png"), slot.getWidth(),
                    slot.getHeight());
        }

        List<String> problems = findProblems(decorations);

        assertTrue(problems.isEmpty(), problems.toString());
    }

    /**
     * Reports PNGs outside a slot folder directly under the root and PNGs whose dimensions differ from their slot's.
     * Returns the diagnostics in path order.
     */
    private static List<String> findProblems(Path decorationsRoot) throws IOException {
        List<String> problems = new ArrayList<>();
        List<Path> pngs;
        try (Stream<Path> files = Files.walk(decorationsRoot)) {
            pngs = files.filter(path -> path.getFileName().toString().endsWith(".png")).sorted().toList();
        }
        for (Path png : pngs) {
            Path relative = decorationsRoot.relativize(png);
            PageDecorationSlot slot = null;
            if (relative.getNameCount() == 2) {
                String folderName = relative.getName(0).toString();
                for (PageDecorationSlot candidate : PageDecorationSlot.values()) {
                    if (candidate.getFolderName().equals(folderName)) {
                        slot = candidate;
                    }
                }
            }
            if (slot == null) {
                problems.add(relative + " is not directly inside a folder named for a slot");
                continue;
            }
            BufferedImage image = ImageIO.read(png.toFile());
            if (image.getWidth() != slot.getWidth() || image.getHeight() != slot.getHeight()) {
                problems.add(relative + " is " + image.getWidth() + "x" + image.getHeight() + ", but its slot is "
                        + slot.getWidth() + "x" + slot.getHeight());
            }
        }
        return problems;
    }

    private static void writePng(Path path, int width, int height) throws IOException {
        Files.createDirectories(path.getParent());
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", path.toFile());
    }

}
