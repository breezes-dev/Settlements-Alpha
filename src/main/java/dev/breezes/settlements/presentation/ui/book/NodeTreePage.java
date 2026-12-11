package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.presentation.ui.pages.PageTextBlockNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Set;

/**
 * A book page backed by a laid-out content tree that can be fixed or rebuilt from the villager's facts. Its background
 * stays fixed when the content changes.
 */
@ClientSide
public final class NodeTreePage implements BookPage {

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
     * The facts used to build the current content. Always {@link VillagerBookFacts#NONE} on a fixed page.
     */
    private VillagerBookFacts shownFacts = VillagerBookFacts.NONE;

    /**
     * Whether scrolling or a content rebuild has invalidated the last drawing.
     */
    private boolean changedSinceDrawn;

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
    }

    /**
     * Rebuilds and lays out the content and marks the page for redraw. Does nothing when the given facts equal those
     * the content was built from in every group the page reads. Preserves scroll offsets for matching text blocks as
     * defined by {@link PageNode#keepScrollFrom(PageNode)}.
     *
     * @param facts the villager's facts to display, any of whose groups may be missing
     * @throws IllegalStateException if the page has fixed content
     */
    void showFacts(@Nonnull VillagerBookFacts facts) {
        Validate.validState(this.treeBuilder != null, "The page's tree never changes");
        if (facts.equalsInGroups(this.shownFacts, this.treeBuilder.groupsRead())) {
            return;
        }

        PageNode rebuiltTree = this.treeBuilder.buildTree(facts);
        rebuiltTree.layOut(this.font, PageColumn.TOP);
        // Restoring scroll before the next draw keeps the rebuilt text from flashing at its starting position
        rebuiltTree.keepScrollFrom(this.tree);
        this.tree = rebuiltTree;
        this.shownFacts = facts;
        this.changedSinceDrawn = true;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas) {
        PageBackgroundDeal.drawBackground(canvas, this.backgroundTexture, this.side);
        this.tree.draw(canvas, this.font);
        this.changedSinceDrawn = false;
    }

    @Override
    public boolean needsRedraw() {
        return this.changedSinceDrawn;
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        return this.tree.hitTestAt(pageX, pageY);
    }

    @Override
    public boolean scrollAt(int pageX, int pageY, double wheelAmount) {
        PageTextBlockNode block = this.tree.findScrollingBlockAt(pageX, pageY);
        if (block == null) {
            return false;
        }
        if (block.scrollByWheel(wheelAmount)) {
            this.changedSinceDrawn = true;
        }
        return true;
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
         * Builds a content tree for the given facts.
         *
         * @param facts the villager's facts to display, any of whose groups may be missing
         * @return the content before layout
         */
        PageNode buildTree(@Nonnull VillagerBookFacts facts);

    }

}
