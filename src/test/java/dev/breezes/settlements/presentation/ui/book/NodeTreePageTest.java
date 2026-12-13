package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import javax.annotation.Nonnull;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeTreePageTest {

    private static final int PROBE_X = PageColumn.LEFT + 1;
    private static final int PROBE_Y = PageColumn.TOP + 1;

    private final CountingTreeBuilder treeBuilder = new CountingTreeBuilder();
    private final NodeTreePage page = new NodeTreePage(this.treeBuilder,
            ResourceLocation.fromNamespaceAndPath("settlements", "test_paper"), PageSide.LEFT,
            new Font(id -> null, false));
    private final PageCanvas canvas = Mockito.mock(PageCanvas.class);
    private final int buildsBeforeAnyFacts = this.treeBuilder.builds;

    @Test
    void severalFactsShownBeforeADraw_buildTheContentOnce() {
        // Act
        this.page.showFacts(factsWithTodaySerial(1));
        this.page.showFacts(factsWithTodaySerial(2));
        this.page.showFacts(factsWithTodaySerial(3));
        this.page.draw(this.canvas);
        this.page.draw(this.canvas);

        // Assert
        assertEquals(this.buildsBeforeAnyFacts + 1, this.treeBuilder.builds);
        assertEquals(3, this.treeBuilder.lastBuiltTodaySerial);
    }

    @Test
    void factsReturningToTheShownOnesBeforeADraw_buildNothing() {
        // Arrange
        this.page.showFacts(factsWithTodaySerial(1));
        this.page.draw(this.canvas);
        int buildsAfterFirstDraw = this.treeBuilder.builds;

        // Act
        this.page.showFacts(factsWithTodaySerial(2));
        this.page.showFacts(factsWithTodaySerial(1));
        boolean redrawNeeded = this.page.needsRedraw();
        this.page.draw(this.canvas);

        // Assert
        assertFalse(redrawNeeded);
        assertEquals(buildsAfterFirstDraw, this.treeBuilder.builds);
    }

    @Test
    void hitTestAfterShowingFacts_seesTheRebuiltContent() {
        // Arrange
        this.page.showFacts(factsWithTodaySerial(7));

        // Act
        PageHit hit = this.page.hitTestAt(PROBE_X, PROBE_Y);

        // Assert
        assertNotNull(hit);
        assertEquals("serial 7", hit.narration().getString());
    }

    @Test
    void scrollAfterShowingFacts_rebuildsTheContent() {
        // Arrange
        this.page.showFacts(factsWithTodaySerial(7));

        // Act
        this.page.scrollAt(PROBE_X, PROBE_Y, 1.0);

        // Assert
        assertEquals(this.buildsBeforeAnyFacts + 1, this.treeBuilder.builds);
    }

    @Test
    void changeInAGroupThePageDoesNotRead_buildsNothing() {
        // Act
        this.page.showFacts(factsWithTomorrowPlan());
        boolean redrawNeeded = this.page.needsRedraw();
        this.page.draw(this.canvas);

        // Assert
        assertFalse(redrawNeeded);
        assertEquals(this.buildsBeforeAnyFacts, this.treeBuilder.builds);
    }

    @Test
    void needsRedraw_reportsAStalePageWithoutRebuildingIt() {
        // Act
        this.page.showFacts(factsWithTodaySerial(4));
        boolean redrawNeeded = this.page.needsRedraw();

        // Assert
        assertTrue(redrawNeeded);
        assertEquals(this.buildsBeforeAnyFacts, this.treeBuilder.builds);
    }

    private static VillagerBookFacts factsWithTodaySerial(int planSerial) {
        return VillagerBookFacts.NONE.withDayPlan(VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(planSerial)
                .plan(VillagerDayFixtures.planBuilder().build())
                .build());
    }

    private static VillagerBookFacts factsWithTomorrowPlan() {
        return VillagerBookFacts.NONE.withDayPlan(VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TOMORROW)
                .planSerial(0)
                .plan(VillagerDayFixtures.planBuilder().installedAt(null).build())
                .build());
    }

    /**
     * Reads only today's plan, counts its builds, and answers one hit that names the serial it was built from.
     */
    private static final class CountingTreeBuilder implements NodeTreePage.TreeBuilder {

        int builds;
        int lastBuiltTodaySerial;

        @Override
        public Set<VillagerBookFacts.Group> groupsRead() {
            return Set.of(VillagerBookFacts.Group.TODAY_PLAN);
        }

        @Override
        public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
            this.builds++;
            this.lastBuiltTodaySerial = facts.todayPlan() == null ? 0 : facts.todayPlan().planSerial();
            return new StubNode(Component.literal("serial " + this.lastBuiltTodaySerial));
        }

    }

    private static final class StubNode extends PageNode {

        private final PageHit answer;

        StubNode(Component narration) {
            super(PageColumn.LEFT, PageColumn.WIDTH);
            this.answer = PageHit.builder().narration(narration).build();
        }

        @Override
        protected int layOutContent(@Nonnull Font font, int top) {
            this.setHit(this.answer);
            return 20;
        }

        @Override
        public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        }

    }

}
