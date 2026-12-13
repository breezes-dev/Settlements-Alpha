package dev.breezes.settlements.presentation.ui.pages;

/**
 * A page node that shows different content as the cycle steps, such as an item grid's group cells.
 */
public interface PageCyclingNode {

    /**
     * Returns whether the node now shows content that changes from one cycle step to the next.
     * <p>
     * It runs on every frame the page is on screen and allocates nothing.
     */
    boolean showsCyclingContent();

    /**
     * Sets the cycle step the node's next draw shows. The node shows step 0 until this is called.
     *
     * @param cycleStep any step, negative included
     */
    void showCycleStep(long cycleStep);

}
