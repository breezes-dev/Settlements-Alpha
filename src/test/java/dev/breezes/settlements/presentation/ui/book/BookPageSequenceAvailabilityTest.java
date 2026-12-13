package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageHit;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookPageSequenceAvailabilityTest {

    private static final int TODAY = 0;
    private static final int TOMORROW = 1;

    @Test
    void firstSpreadWithAnotherRule_isRefusedEvenWhenTheRuleAllowsOpening() {
        // Arrange
        Map<BookChapter, List<BookSpread>> spreads = spreadsWithTodayAndTomorrow();
        BookSpread openableSpread = spreadBuilder().availability(facts -> null).build();
        spreads.put(BookChapter.PERSONA, List.of(openableSpread));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> new BookPageSequence(spreads, List.of()));
    }

    @Test
    void newSequence_hasOnlyTomorrowUnavailable() {
        // Act
        BookPageSequence sequence = new BookPageSequence(spreadsWithTodayAndTomorrow(), List.of());

        // Assert
        assertNull(sequence.getAppliedUnavailableReason(BookChapter.DAY, TODAY));
        assertNotNull(sequence.getAppliedUnavailableReason(BookChapter.DAY, TOMORROW));
    }

    @Test
    void planForTomorrow_makesTomorrowAvailableOnlyOnceApplied() {
        // Arrange
        BookPageSequence sequence = new BookPageSequence(spreadsWithTodayAndTomorrow(), List.of());

        // Act
        sequence.showFacts(VillagerBookFacts.NONE.withDayPlan(tomorrowSnapshot(tomorrowPlan())));
        Component reasonBeforeApply = sequence.getAppliedUnavailableReason(BookChapter.DAY, TOMORROW);
        boolean firstApplyChanged = sequence.applyLatestAvailability();
        Component reasonAfterApply = sequence.getAppliedUnavailableReason(BookChapter.DAY, TOMORROW);
        boolean secondApplyChanged = sequence.applyLatestAvailability();

        // Assert
        assertNotNull(reasonBeforeApply);
        assertTrue(firstApplyChanged);
        assertNull(reasonAfterApply);
        assertFalse(secondApplyChanged);
    }

    @Test
    void snapshotReportingNoPlan_makesTomorrowUnavailableAgain() {
        // Arrange
        BookPageSequence sequence = new BookPageSequence(spreadsWithTodayAndTomorrow(), List.of());
        sequence.showFacts(VillagerBookFacts.NONE.withDayPlan(tomorrowSnapshot(tomorrowPlan())));
        sequence.applyLatestAvailability();

        // Act
        sequence.showFacts(VillagerBookFacts.NONE.withDayPlan(tomorrowSnapshot(null)));
        boolean applyChanged = sequence.applyLatestAvailability();

        // Assert
        assertTrue(applyChanged);
        assertNotNull(sequence.getAppliedUnavailableReason(BookChapter.DAY, TOMORROW));
    }

    /**
     * One spread in each chapter but Day, which has Today and Tomorrow. Only Tomorrow's spread sets a rule.
     */
    private static Map<BookChapter, List<BookSpread>> spreadsWithTodayAndTomorrow() {
        Map<BookChapter, List<BookSpread>> spreads = new EnumMap<>(BookChapter.class);
        for (BookChapter chapter : BookChapter.values()) {
            spreads.put(chapter, List.of(spreadBuilder().build()));
        }
        BookSpread tomorrow = spreadBuilder()
                .availability(BookPageSequence.createTomorrowAvailabilityRule())
                .build();
        spreads.put(BookChapter.DAY, List.of(spreadBuilder().build(), tomorrow));
        return spreads;
    }

    private static BookSpread.BookSpreadBuilder spreadBuilder() {
        return BookSpread.builder()
                .name(Component.literal("spread"))
                .leftPage(new StubPage())
                .rightPage(new StubPage());
    }

    private static VillagerDayPlan tomorrowPlan() {
        return VillagerDayFixtures.planBuilder().installedAt(null).build();
    }

    private static VillagerDayPlanSnapshot tomorrowSnapshot(@Nullable VillagerDayPlan plan) {
        return VillagerDayPlanSnapshot.builder().day(VillagerDayPlanDay.TOMORROW).planSerial(0).plan(plan).build();
    }

    private static final class StubPage implements BookPage {

        @Override
        public void draw(@Nonnull PageCanvas canvas) {
        }

        @Override
        public boolean needsRedraw() {
            return false;
        }

        @Nullable
        @Override
        public PageHit hitTestAt(int pageX, int pageY) {
            return null;
        }

        @Override
        public boolean scrollAt(int pageX, int pageY, double wheelAmount) {
            return false;
        }

    }

}
