package dev.breezes.settlements.presentation.ui.pages;

import net.minecraft.client.gui.Font;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageRowListNodeTest {

    private static final int LIST_TOP = 20;
    private static final int ROW_HEIGHT = 10;
    private static final int ROW_COUNT = 6;

    /**
     * Four whole rows fit with 5 px to spare, enough for a peek.
     */
    private static final int VIEWPORT_HEIGHT = 4 * ROW_HEIGHT + 5;

    private static final int X_INSIDE_ROWS = PageColumn.LEFT + 5;
    private static final int PAST_LAST_SHOWN_ROW_Y = LIST_TOP + 4 * ROW_HEIGHT + 2;

    private final Font font = new Font(id -> null, false);

    private final List<TestRowNode> rows = new ArrayList<>();

    private PageRowListNode listOfRows(int rowCount, boolean peeks, Object identity) {
        this.rows.clear();
        PageRowListNode.Builder builder = PageRowListNode.inViewport(VIEWPORT_HEIGHT, identity);
        if (peeks) {
            builder.peeking();
        }
        for (int row = 0; row < rowCount; row++) {
            TestRowNode rowNode = new TestRowNode(PageColumn.LEFT, 100, ROW_HEIGHT);
            this.rows.add(rowNode);
            builder.row("row" + row, rowNode);
        }
        PageRowListNode list = builder.build();
        list.layOut(this.font, LIST_TOP);
        return list;
    }

    private static int yInRow(int shownRow) {
        return LIST_TOP + shownRow * ROW_HEIGHT + 1;
    }

    @Test
    void hitTestAt_answersTheShownRowsHits() {
        PageRowListNode list = listOfRows(ROW_COUNT, false, "list");

        for (int shownRow = 0; shownRow < 4; shownRow++) {
            assertSame(this.rows.get(shownRow).getOwnHit(), list.hitTestAt(X_INSIDE_ROWS, yInRow(shownRow)));
        }
    }

    @Test
    void hitTestAt_answersNothingOnThePeekRow() {
        // Counterexample: a peek that answers hits would give hover boxes to a half-hidden row
        PageRowListNode list = listOfRows(ROW_COUNT, true, "list");

        assertNull(list.hitTestAt(X_INSIDE_ROWS, PAST_LAST_SHOWN_ROW_Y));
    }

    @Test
    void hitTestAt_answersNothingOnThePaperBelowTheLastShownRow() {
        PageRowListNode list = listOfRows(ROW_COUNT, false, "list");

        assertNull(list.hitTestAt(X_INSIDE_ROWS, PAST_LAST_SHOWN_ROW_Y));
    }

    @Test
    void hitTestAt_answersNothingOutsideTheViewport() {
        PageRowListNode list = listOfRows(ROW_COUNT, true, "list");

        assertNull(list.hitTestAt(X_INSIDE_ROWS, LIST_TOP - 1));
        assertNull(list.hitTestAt(X_INSIDE_ROWS, LIST_TOP + VIEWPORT_HEIGHT));
    }

    @Test
    void hitTestAt_answersTheNewlyShownRowAtAFixedY_afterAWheelScroll() {
        // Counterexample: rows left at their old tops would keep answering where the first row was
        PageRowListNode list = listOfRows(ROW_COUNT, false, "list");

        boolean moved = list.scrollByWheel(-1.0);

        assertTrue(moved);
        assertSame(this.rows.get(1).getOwnHit(), list.hitTestAt(X_INSIDE_ROWS, yInRow(0)));
        assertSame(this.rows.get(4).getOwnHit(), list.hitTestAt(X_INSIDE_ROWS, yInRow(3)));
    }

    @Test
    void scrollByWheel_movesTheRowsBounds_toThePageTopsOfTheirNewPlaces() {
        PageRowListNode list = listOfRows(ROW_COUNT, false, "list");

        list.scrollByWheel(-2.0);

        assertEquals(LIST_TOP, this.rows.get(2).getTop());
        assertEquals(LIST_TOP + ROW_HEIGHT, this.rows.get(3).getTop());
    }

    @Test
    void hitTestAt_answersTheRowThatBecameShown_whenThePeekRowScrollsIntoView() {
        PageRowListNode list = listOfRows(ROW_COUNT, true, "list");
        assertNull(list.hitTestAt(X_INSIDE_ROWS, PAST_LAST_SHOWN_ROW_Y));

        list.scrollByWheel(-1.0);

        assertSame(this.rows.get(4).getOwnHit(), list.hitTestAt(X_INSIDE_ROWS, yInRow(3)));
    }

    @Test
    void hitTestAt_reflectsTheKeptPlace_afterKeepScrollPlacesFrom() {
        // Counterexample: a kept place that skips the re-layout would leave bounds at the first row's tops
        PageRowListNode previous = listOfRows(ROW_COUNT, false, "list");
        previous.scrollByWheel(-1.0);
        PageRowListNode rebuilt = listOfRows(ROW_COUNT, false, "list");
        List<TestRowNode> rebuiltRows = new ArrayList<>(this.rows);

        rebuilt.keepScrollPlacesFrom(previous);

        assertSame(rebuiltRows.get(1).getOwnHit(), rebuilt.hitTestAt(X_INSIDE_ROWS, yInRow(0)));
    }

    @Test
    void keepScrollPlacesFrom_startsAtTheInitialRow_whenTheIdentityIsNew() {
        PageRowListNode previous = listOfRows(ROW_COUNT, false, "old list");
        previous.scrollByWheel(-1.0);
        PageRowListNode rebuilt = listOfRows(ROW_COUNT, false, "new list");
        List<TestRowNode> rebuiltRows = new ArrayList<>(this.rows);

        rebuilt.keepScrollPlacesFrom(previous);

        assertSame(rebuiltRows.get(0).getOwnHit(), rebuilt.hitTestAt(X_INSIDE_ROWS, yInRow(0)));
    }

    @Test
    void findScrollingNodeAt_givesTheList_whileTheRowsOverflow_includingAtTheEnd() {
        PageRowListNode list = listOfRows(ROW_COUNT, false, "list");

        assertSame(list, list.findScrollingNodeAt(X_INSIDE_ROWS, yInRow(0)));
        // The thumb lies inside the node's width
        assertSame(list, list.findScrollingNodeAt(PageScrollThumb.LEFT, yInRow(0)));
        list.scrollByWheel(-100.0);
        assertSame(list, list.findScrollingNodeAt(X_INSIDE_ROWS, yInRow(0)));
    }

    @Test
    void findScrollingNodeAt_givesNothing_whenTheRowsFit() {
        PageRowListNode list = listOfRows(2, false, "list");

        assertNull(list.findScrollingNodeAt(X_INSIDE_ROWS, yInRow(0)));
    }

    @Test
    void findScrollingNodeAt_givesNothing_outsideTheViewport() {
        PageRowListNode list = listOfRows(ROW_COUNT, false, "list");

        assertNull(list.findScrollingNodeAt(X_INSIDE_ROWS, LIST_TOP + VIEWPORT_HEIGHT));
    }

    @Test
    void scrollByWheel_reportsNoChange_whenTheRowsFit() {
        PageRowListNode list = listOfRows(2, false, "list");

        assertFalse(list.scrollByWheel(-1.0));
    }

    @Test
    void inViewportDownTo_takesTheRoomBetweenItsTopAndTheBottomEdge() {
        // Arrange
        int bottomEdge = LIST_TOP + VIEWPORT_HEIGHT;
        PageRowListNode shortLead = downToList(bottomEdge);
        PageRowListNode longLead = downToList(bottomEdge);

        // Act
        shortLead.layOut(this.font, LIST_TOP);
        longLead.layOut(this.font, LIST_TOP + 2 * ROW_HEIGHT);

        // Assert
        assertEquals(VIEWPORT_HEIGHT, shortLead.getHeight());
        assertEquals(VIEWPORT_HEIGHT - 2 * ROW_HEIGHT, longLead.getHeight());
        assertNull(longLead.hitTestAt(X_INSIDE_ROWS, bottomEdge));
    }

    @Test
    void inViewportDownTo_showsOnlyTheRowsThatFitInTheRoomItIsGiven() {
        // Arrange
        PageRowListNode list = downToList(LIST_TOP + VIEWPORT_HEIGHT);
        list.layOut(this.font, LIST_TOP + 2 * ROW_HEIGHT);

        // Act
        PageHit lastShown = list.hitTestAt(X_INSIDE_ROWS, LIST_TOP + 2 * ROW_HEIGHT + ROW_HEIGHT + 1);
        PageHit pastTheEdge = list.hitTestAt(X_INSIDE_ROWS, LIST_TOP + VIEWPORT_HEIGHT);

        // Assert
        assertSame(this.rows.get(1).getOwnHit(), lastShown);
        assertNull(pastTheEdge);
    }

    @Test
    void inViewportDownTo_rejectsATopNotAboveTheBottomEdge() {
        PageRowListNode list = downToList(LIST_TOP);

        assertThrows(IllegalStateException.class, () -> list.layOut(this.font, LIST_TOP));
    }

    private PageRowListNode downToList(int bottomEdge) {
        this.rows.clear();
        PageRowListNode.Builder builder = PageRowListNode.inViewportDownTo(bottomEdge, "list");
        for (int row = 0; row < ROW_COUNT; row++) {
            TestRowNode rowNode = new TestRowNode(PageColumn.LEFT, 100, ROW_HEIGHT);
            this.rows.add(rowNode);
            builder.row("row" + row, rowNode);
        }
        return builder.build();
    }

    @Test
    void builder_rejectsADuplicateKey() {
        PageRowListNode.Builder builder = PageRowListNode.inViewport(VIEWPORT_HEIGHT, "list")
                .row("same", new TestRowNode(PageColumn.LEFT, 100, ROW_HEIGHT));

        assertThrows(IllegalArgumentException.class,
                () -> builder.row("same", new TestRowNode(PageColumn.LEFT, 100, ROW_HEIGHT)));
    }

    @Test
    void builder_acceptsARowEndingJustBeforeTheThumbsClearance_andRejectsOnePastIt() {
        int widthToTheLimit = PageScrollThumb.CONTENT_RIGHT_LIMIT - PageColumn.LEFT;
        PageRowListNode.Builder builder = PageRowListNode.inViewport(VIEWPORT_HEIGHT, "list");

        builder.row("fits", new TestRowNode(PageColumn.LEFT, widthToTheLimit, ROW_HEIGHT));
        assertThrows(IllegalArgumentException.class,
                () -> builder.row("too wide", new TestRowNode(PageColumn.LEFT, widthToTheLimit + 1, ROW_HEIGHT)));
    }

    @Test
    void builder_rejectsARowThatIsAScrollingNode() {
        PageRowListNode.Builder builder = PageRowListNode.inViewport(VIEWPORT_HEIGHT, "list");

        assertThrows(IllegalArgumentException.class, () -> builder.row("nested", new TestScrollingNode("inner")));
    }

    @Test
    void builder_rejectsARowThatContainsAScrollingNode() {
        // Counterexample: checking only the row itself would let a container smuggle in a nested scroll
        PageNode container = PageStackNode.startingWith(new TestScrollingNode("inner")).build();
        PageRowListNode.Builder builder = PageRowListNode.inViewport(VIEWPORT_HEIGHT, "list");

        assertThrows(IllegalArgumentException.class, () -> builder.row("container", container));
    }

}
