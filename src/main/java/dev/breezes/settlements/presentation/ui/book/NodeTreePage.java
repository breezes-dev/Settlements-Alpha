package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageCyclingNode;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageScrollingNode;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ClientMonotonicClock;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Set;

/**
 * A book page backed by a laid-out content tree that can be fixed or rebuilt from the villager's facts. Its background
 * stays fixed when the content changes.
 * <p>
 * Drawing, hit tests, and scrolling allocate nothing in this mod's code, except to rebuild a stale page, which
 * whichever of them comes first does, to lay a scrolled row list's shown rows out again at their new places, and for
 * whatever a node documents that its drawing makes.
 */
@ClientSide
public final class NodeTreePage implements BookPage {

    /**
     * How long one cycle step lasts, which every cycling node on every page shares.
     */
    private static final long CYCLE_STEP_MILLIS = ClientMonotonicClock.millisIn(ClockTicks.seconds(1));

    /**
     * The source of replacement content, or null if the page has fixed content.
     */
    @Nullable
    private final TreeBuilder treeBuilder;

    private final ResourceLocation backgroundTexture;
    private final PageSide side;
    private final Font font;

    /**
     * The page content laid out from the top of the content column.
     */
    private PageNode tree;

    /**
     * The nodes of the laid-out content that change with the cycle step, in tree order.
     */
    private PageCyclingNode[] cyclingNodes;

    /**
     * The facts used to build the current content. Always {@link VillagerBookFacts#NONE} on a fixed page.
     */
    private VillagerBookFacts shownFacts = VillagerBookFacts.NONE;

    /**
     * The latest facts given to the page, which the next rebuild shows. Always {@link VillagerBookFacts#NONE} on a
     * fixed page.
     */
    private VillagerBookFacts latestFacts = VillagerBookFacts.NONE;

    /**
     * Whether the content awaits a rebuild.
     */
    private boolean stale;

    /**
     * Whether the item tags were reloaded since the content was built. Always false on a page whose builder does not
     * resolve tags.
     */
    private boolean tagsReloaded;

    /**
     * Whether scrolling or a content rebuild has invalidated the last drawing.
     */
    private boolean changedSinceDrawn;

    /**
     * The cycle step the last draw showed, meaningful once the page has been drawn.
     */
    private long drawnCycleStep;

    /**
     * Creates a page with fixed content and lays it out.
     *
     * @param tree              the page content to lay out
     * @param backgroundTexture the page's paper texture
     * @param side              the side of the gutter on which the page lies
     * @param font              the font for layout and drawing
     */
    NodeTreePage(@Nonnull PageNode tree,
                 @Nonnull ResourceLocation backgroundTexture,
                 @Nonnull PageSide side,
                 @Nonnull Font font) {
        this(null, tree, backgroundTexture, side, font);
    }

    /**
     * Creates a page from villager facts and lays out its initial content with all groups absent.
     *
     * @param treeBuilder       the source of page content, including content for missing facts
     * @param backgroundTexture the page's paper texture
     * @param side              the side of the gutter on which the page lies
     * @param font              the font for layout and drawing
     */
    public NodeTreePage(@Nonnull TreeBuilder treeBuilder,
                        @Nonnull ResourceLocation backgroundTexture,
                        @Nonnull PageSide side,
                        @Nonnull Font font) {
        this(treeBuilder, treeBuilder.buildTree(VillagerBookFacts.NONE), backgroundTexture, side, font);
    }

    private NodeTreePage(@Nullable TreeBuilder treeBuilder,
                         @Nonnull PageNode tree,
                         @Nonnull ResourceLocation backgroundTexture,
                         @Nonnull PageSide side,
                         @Nonnull Font font) {
        this.treeBuilder = treeBuilder;
        this.tree = tree;
        this.backgroundTexture = backgroundTexture;
        this.side = side;
        this.font = font;
        tree.layOut(font, PageColumn.TOP);
        this.cyclingNodes = collectCyclingNodes(tree);
    }

    /**
     * Records the facts the content should show and marks the page stale when they differ from the shown ones in a
     * group the page reads. Facts equal to the shown ones in every such group clear the mark, unless the tags were
     * reloaded since the content was built. The rebuild itself waits for the page's next draw, hit test, or scroll, so
     * facts arriving together cost one rebuild, and a page out of sight rebuilds only once it is shown.
     *
     * @param facts the villager's facts to display, any of whose groups may be missing
     * @throws IllegalStateException if the page has fixed content
     */
    void showFacts(@Nonnull VillagerBookFacts facts) {
        Validate.validState(this.treeBuilder != null, "The page's tree never changes");
        this.latestFacts = facts;
        this.stale = this.tagsReloaded || !facts.equalsInGroups(this.shownFacts, this.treeBuilder.groupsRead());
    }

    /**
     * Marks content that depends on item tags for a rebuild. Does nothing for fixed content.
     */
    void markItemTagsReloaded() {
        if (this.treeBuilder == null || !this.treeBuilder.dependsOnItemTags()) {
            return;
        }
        this.tagsReloaded = true;
        this.stale = true;
    }

    /**
     * Rebuilds and lays out the content from the latest facts when the page is stale, and marks the page for redraw.
     * Each scrolling node keeps the reader's place from the node it continues, as
     * {@link PageNode#keepScrollPlacesFrom(PageNode)} defines.
     */
    private void rebuildIfStale() {
        if (!this.stale) {
            return;
        }

        PageNode rebuiltTree = this.treeBuilder.buildTree(this.latestFacts);
        rebuiltTree.layOut(this.font, PageColumn.TOP);
        // Restoring scroll before the next draw keeps the rebuilt content from flashing at its starting position
        rebuiltTree.keepScrollPlacesFrom(this.tree);
        this.tree = rebuiltTree;
        this.cyclingNodes = collectCyclingNodes(rebuiltTree);
        this.shownFacts = this.latestFacts;
        this.stale = false;
        this.tagsReloaded = false;
        this.changedSinceDrawn = true;
    }

    /**
     * Draws the background and the content, with every cycling node showing the current cycle step. Rebuilds the
     * content first when the page is stale.
     */
    @Override
    public void draw(@Nonnull PageCanvas canvas) {
        this.rebuildIfStale();
        long cycleStep = currentCycleStep();
        for (PageCyclingNode cyclingNode : this.cyclingNodes) {
            cyclingNode.showCycleStep(cycleStep);
        }
        this.drawnCycleStep = cycleStep;
        PageBackgroundDeal.drawBackground(canvas, this.backgroundTexture, this.side);
        this.tree.draw(canvas, this.font);
        this.changedSinceDrawn = false;
    }

    /**
     * Returns whether the page is stale, the content or the scroll changed since the last draw, or a node shows
     * cycling content and the cycle step is no longer the one last drawn. It does not rebuild, and it reads the clock
     * only while a node shows cycling content.
     */
    @Override
    public boolean needsRedraw() {
        if (this.stale || this.changedSinceDrawn) {
            return true;
        }
        for (PageCyclingNode cyclingNode : this.cyclingNodes) {
            if (cyclingNode.showsCyclingContent()) {
                return currentCycleStep() != this.drawnCycleStep;
            }
        }
        return false;
    }

    /**
     * Returns what lies at the page pixel, rebuilding the content first when the page is stale.
     */
    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        this.rebuildIfStale();
        return this.tree.hitTestAt(pageX, pageY);
    }

    /**
     * Scrolls whatever scrolls at the page pixel, rebuilding the content first when the page is stale.
     */
    @Override
    public boolean scrollAt(int pageX, int pageY, double wheelAmount) {
        this.rebuildIfStale();
        PageScrollingNode scrollingNode = this.tree.findScrollingNodeAt(pageX, pageY);
        if (scrollingNode == null) {
            return false;
        }
        if (scrollingNode.scrollByWheel(wheelAmount)) {
            this.changedSinceDrawn = true;
        }
        return true;
    }

    private static PageCyclingNode[] collectCyclingNodes(@Nonnull PageNode tree) {
        return tree.collectNodesOfType(PageCyclingNode.class).toArray(new PageCyclingNode[0]);
    }

    private static long currentCycleStep() {
        return Math.floorDiv(ClientMonotonicClock.nowMillis(), CYCLE_STEP_MILLIS);
    }

    /**
     * Source of page content for the villager's facts.
     */
    public interface TreeBuilder {

        /**
         * The fact groups the content reads. The content must not depend on any other group.
         */
        Set<VillagerBookFacts.Group> groupsRead();

        /**
         * Whether the content depends on the client's item tags. Defaults to false.
         */
        default boolean dependsOnItemTags() {
            return false;
        }

        /**
         * Builds a content tree for the given facts.
         *
         * @param facts the villager's facts to display, any of whose groups may be missing
         * @return the content before layout
         */
        PageNode buildTree(@Nonnull VillagerBookFacts facts);

    }

}
