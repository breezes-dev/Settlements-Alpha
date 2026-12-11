package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageSide;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageTurnArrowTest {

    @Test
    void carriedBy_givesNoPageAnArrow_inAChapterOfOneSpread() {
        // Act
        PageTurnArrow onLeft = PageTurnArrow.carriedBy(PageSide.LEFT, 0, 1);
        PageTurnArrow onRight = PageTurnArrow.carriedBy(PageSide.RIGHT, 0, 1);

        // Assert: an arrow here would turn to a spread the chapter doesn't hold
        assertNull(onLeft);
        assertNull(onRight);
    }

    @Test
    void carriedBy_pointsTheTwoSpreadsAtEachOther_inAChapterOfTwo() {
        // Act
        PageTurnArrow firstLeft = PageTurnArrow.carriedBy(PageSide.LEFT, 0, 2);
        PageTurnArrow firstRight = PageTurnArrow.carriedBy(PageSide.RIGHT, 0, 2);
        PageTurnArrow secondLeft = PageTurnArrow.carriedBy(PageSide.LEFT, 1, 2);
        PageTurnArrow secondRight = PageTurnArrow.carriedBy(PageSide.RIGHT, 1, 2);

        // Assert: an outward arrow points past the chapter and a missing inward arrow makes a spread unreachable
        assertNull(firstLeft);
        assertEquals(PageTurnArrow.FORWARD, firstRight);
        assertEquals(PageTurnArrow.BACK, secondLeft);
        assertNull(secondRight);
    }

    @Test
    void carriedBy_givesTheMiddleSpreadBothArrows_andEachEndOnlyTheOneInward_inAChapterOfThree() {
        // Act
        PageTurnArrow firstLeft = PageTurnArrow.carriedBy(PageSide.LEFT, 0, 3);
        PageTurnArrow firstRight = PageTurnArrow.carriedBy(PageSide.RIGHT, 0, 3);
        PageTurnArrow middleLeft = PageTurnArrow.carriedBy(PageSide.LEFT, 1, 3);
        PageTurnArrow middleRight = PageTurnArrow.carriedBy(PageSide.RIGHT, 1, 3);
        PageTurnArrow lastLeft = PageTurnArrow.carriedBy(PageSide.LEFT, 2, 3);
        PageTurnArrow lastRight = PageTurnArrow.carriedBy(PageSide.RIGHT, 2, 3);

        // Assert: a rule that only tells the first spread from the second strands the middle spread with one way out
        assertNull(firstLeft);
        assertEquals(PageTurnArrow.FORWARD, firstRight);
        assertEquals(PageTurnArrow.BACK, middleLeft);
        assertEquals(PageTurnArrow.FORWARD, middleRight);
        assertEquals(PageTurnArrow.BACK, lastLeft);
        assertNull(lastRight);
    }

    @Test
    void everyArrowCarried_turnsToTheNeighboringSpreadOfTheChapter() {
        for (int spreadCount = 1; spreadCount <= 3; spreadCount++) {
            for (int spreadIndex = 0; spreadIndex < spreadCount; spreadIndex++) {
                for (PageSide side : PageSide.values()) {
                    // Act
                    PageTurnArrow arrow = PageTurnArrow.carriedBy(side, spreadIndex, spreadCount);
                    if (arrow == null) {
                        continue;
                    }
                    int turnedTo = arrow.spreadIndexTurnedTo(spreadIndex);

                    // Assert: a step against the arrow can leave the chapter or turn the wrong way from a middle
                    // spread, and a long or zero step can skip a spread or stay put
                    String message = side + " page of spread " + spreadIndex + " of " + spreadCount;
                    assertTrue(turnedTo >= 0 && turnedTo < spreadCount, message);
                    assertEquals(1, Math.abs(turnedTo - spreadIndex), message);
                    assertEquals(arrow == PageTurnArrow.FORWARD, turnedTo > spreadIndex, message);
                }
            }
        }
    }

}
