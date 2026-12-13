package dev.breezes.settlements.presentation.ui.pages;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PageKeepScrollPlacesTest {

    private static TestRowNode aRow() {
        return new TestRowNode(PageColumn.LEFT, PageColumn.WIDTH, 10);
    }

    private static PageStackNode stackOf(PageNode first, PageNode... rest) {
        PageStackNode.Builder builder = PageStackNode.startingWith(first);
        for (PageNode node : rest) {
            builder.thenAfterGap(0, node);
        }
        return builder.build();
    }

    private static PageLayersNode layersOf(PageNode first, PageNode... rest) {
        PageLayersNode.Builder builder = PageLayersNode.layers().atContainerTop(first);
        for (PageNode node : rest) {
            builder.atContainerTop(node);
        }
        return builder.build();
    }

    @Test
    void keepScrollPlacesFrom_keepsThePlace_ofANodeThatMovedBecauseANodeAppearedAboveIt() {
        // Counterexample: matching by tree position would pair the new row's slot with the old node and lose it
        TestScrollingNode before = new TestScrollingNode("list");
        TestScrollingNode after = new TestScrollingNode("list");
        PageNode previousTree = stackOf(before);
        PageNode rebuiltTree = stackOf(aRow(), after);

        rebuiltTree.keepScrollPlacesFrom(previousTree);

        assertSame(before, after.getKeptPlaceFrom());
    }

    @Test
    void keepScrollPlacesFrom_keepsThePlace_ofANodeThatMovedBetweenContainerKinds() {
        // Counterexample: a match that required the same container types would drop this one
        TestScrollingNode before = new TestScrollingNode("list");
        TestScrollingNode after = new TestScrollingNode("list");
        PageNode previousTree = stackOf(aRow(), layersOf(before));
        PageNode rebuiltTree = layersOf(stackOf(after));

        rebuiltTree.keepScrollPlacesFrom(previousTree);

        assertSame(before, after.getKeptPlaceFrom());
    }

    @Test
    void keepScrollPlacesFrom_pairsNodesWithEqualIdentitiesInTreeOrder_eachPredecessorOnce() {
        // Counterexample: pairing every node with the first equal predecessor would give both the first
        TestScrollingNode firstBefore = new TestScrollingNode("list");
        TestScrollingNode secondBefore = new TestScrollingNode("list");
        TestScrollingNode firstAfter = new TestScrollingNode("list");
        TestScrollingNode secondAfter = new TestScrollingNode("list");
        PageNode previousTree = stackOf(firstBefore, secondBefore);
        PageNode rebuiltTree = stackOf(firstAfter, secondAfter);

        rebuiltTree.keepScrollPlacesFrom(previousTree);

        assertSame(firstBefore, firstAfter.getKeptPlaceFrom());
        assertSame(secondBefore, secondAfter.getKeptPlaceFrom());
    }

    @Test
    void keepScrollPlacesFrom_leavesAnExtraEqualNodeAlone_whenEveryPredecessorIsUsed() {
        TestScrollingNode before = new TestScrollingNode("list");
        TestScrollingNode firstAfter = new TestScrollingNode("list");
        TestScrollingNode secondAfter = new TestScrollingNode("list");
        PageNode previousTree = stackOf(before);
        PageNode rebuiltTree = stackOf(firstAfter, secondAfter);

        rebuiltTree.keepScrollPlacesFrom(previousTree);

        assertSame(before, firstAfter.getKeptPlaceFrom());
        assertNull(secondAfter.getKeptPlaceFrom());
    }

    @Test
    void keepScrollPlacesFrom_pairsLayerNodesInInsertionOrder() {
        TestScrollingNode firstBefore = new TestScrollingNode("list");
        TestScrollingNode secondBefore = new TestScrollingNode("list");
        TestScrollingNode firstAfter = new TestScrollingNode("list");
        TestScrollingNode secondAfter = new TestScrollingNode("list");
        PageNode previousTree = layersOf(firstBefore, secondBefore);
        PageNode rebuiltTree = layersOf(firstAfter, secondAfter);

        rebuiltTree.keepScrollPlacesFrom(previousTree);

        assertSame(firstBefore, firstAfter.getKeptPlaceFrom());
        assertSame(secondBefore, secondAfter.getKeptPlaceFrom());
    }

    @Test
    void keepScrollPlacesFrom_leavesANodeAlone_whenItContinuesNothing() {
        TestScrollingNode before = new TestScrollingNode("old list");
        TestScrollingNode after = new TestScrollingNode("new list");
        PageNode previousTree = stackOf(before);
        PageNode rebuiltTree = stackOf(after);

        rebuiltTree.keepScrollPlacesFrom(previousTree);

        assertNull(after.getKeptPlaceFrom());
    }

    @Test
    void keepScrollPlacesFrom_forwardsThroughNestedContainers() {
        // Counterexample: a container that does not forward the walk hides the nodes inside it
        TestScrollingNode before = new TestScrollingNode("deep");
        TestScrollingNode after = new TestScrollingNode("deep");
        PageNode previousTree = stackOf(aRow(), layersOf(stackOf(aRow(), before)));
        PageNode rebuiltTree = stackOf(layersOf(stackOf(after)), aRow());

        rebuiltTree.keepScrollPlacesFrom(previousTree);

        assertSame(before, after.getKeptPlaceFrom());
    }

}
