package dev.breezes.settlements.presentation.ui.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BookChapterTest {

    /**
     * The largest chapter count that can give each chapter a distinct depth and leave both blocks with paper.
     */
    private static final int MOST_CHAPTERS = BookFrames.PAPER_DEPTH - 1;

    @Test
    void paperDepthAt_risesStrictlyInReadingOrder_andStaysInsideThePaper_forEveryChapterCountThePaperHolds() {
        for (int chapterCount = 1; chapterCount <= MOST_CHAPTERS; chapterCount++) {
            // Arrange
            int lastDepth = 0;
            for (int chapterIndex = 0; chapterIndex < chapterCount; chapterIndex++) {
                // Act
                int depth = BookChapter.paperDepthAt(chapterIndex, chapterCount);

                // Assert
                String message = "Chapter " + chapterIndex + " of " + chapterCount;
                // A riffle needs a depth change, and the first chapter must leave paper in the left block
                assertTrue(depth > lastDepth, message + " lies no deeper than the one before it");
                // The right block must keep at least one layer
                assertTrue(depth < BookFrames.PAPER_DEPTH, message + " leaves the right block no paper");
                lastDepth = depth;
            }
        }
    }

}
