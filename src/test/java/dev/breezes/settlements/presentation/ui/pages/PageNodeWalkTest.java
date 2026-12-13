package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageNodeWalkTest {

    private static TestRowNode aRow() {
        return new TestRowNode(PageColumn.LEFT, PageColumn.WIDTH, 10);
    }

    @Test
    void collectSubtreeInto_visitsAContainerBeforeItsChildren_inDrawingOrder() {
        // Arrange
        TestRowNode firstRow = aRow();
        TestRowNode nestedRow = aRow();
        TestScrollingNode nestedScroll = new TestScrollingNode("nested");
        PageStackNode nestedStack = PageStackNode.startingWith(nestedRow)
                .thenAfterGap(0, nestedScroll)
                .build();
        TestRowNode lastRow = aRow();
        PageStackNode tree = PageStackNode.startingWith(firstRow)
                .thenAfterGap(0, nestedStack)
                .thenAfterGap(0, lastRow)
                .build();
        List<PageNode> visited = new ArrayList<>();

        // Act
        tree.collectSubtreeInto(visited);

        // Assert
        assertEquals(List.of(tree, firstRow, nestedStack, nestedRow, nestedScroll, lastRow), visited);
    }

    @Test
    void collectNodesOfType_returnsOnlyNodesOfTheType_inTreeOrder() {
        // Arrange
        TestScrollingNode first = new TestScrollingNode("first");
        TestScrollingNode second = new TestScrollingNode("second");
        PageLayersNode tree = PageLayersNode.layers()
                .atContainerTop(first)
                .atContainerTop(aRow())
                .atContainerTop(second)
                .build();

        // Act
        List<PageScrollingNode> scrollingNodes = tree.collectNodesOfType(PageScrollingNode.class);

        // Assert
        assertEquals(2, scrollingNodes.size());
        assertSame(first, scrollingNodes.get(0));
        assertSame(second, scrollingNodes.get(1));
    }

    @Test
    void collectNodesOfType_returnsNothing_whenNoNodeIsOfTheType() {
        // Arrange
        PageNode tree = PageStackNode.startingWith(aRow()).build();

        // Act
        List<PageCyclingNode> cyclingNodes = tree.collectNodesOfType(PageCyclingNode.class);

        // Assert
        assertTrue(cyclingNodes.isEmpty());
    }

}
