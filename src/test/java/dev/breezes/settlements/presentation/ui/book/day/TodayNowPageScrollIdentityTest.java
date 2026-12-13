package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIntendedBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Whether a rebuilt chance list keeps the reader's place or starts again, which the row list decides by the equality
 * of its scroll identity with the list before it.
 */
class TodayNowPageScrollIdentityTest {

    private static final int PLAN_SERIAL = 3;

    @Test
    void chanceList_aResendOfTheSamePlanWithNewProgress_keepsThePlace() {
        // Arrange
        VillagerBookFacts before = todayFacts(PLAN_SERIAL, List.of(true, true));
        VillagerBookFacts after = todayFacts(PLAN_SERIAL, List.of(true, false));

        // Act & Assert
        assertEquals(TodayNowPageTreeBuilder.scrollIdentityOf(before), TodayNowPageTreeBuilder.scrollIdentityOf(after));
    }

    @Test
    void chanceList_aNewPlanSerial_startsAtTheTop() {
        // Arrange
        VillagerBookFacts before = todayFacts(PLAN_SERIAL, List.of(true, true));
        VillagerBookFacts after = todayFacts(PLAN_SERIAL + 1, List.of(true, true));

        // Act & Assert
        assertNotEquals(TodayNowPageTreeBuilder.scrollIdentityOf(before),
                TodayNowPageTreeBuilder.scrollIdentityOf(after));
    }

    private static VillagerDayIntendedBehavior chance() {
        return VillagerDayIntendedBehavior.builder().behaviorIndex(0).reason("").build();
    }

    private static VillagerBookFacts todayFacts(int planSerial, List<Boolean> openChances) {
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(planSerial)
                .plan(VillagerDayFixtures.planBuilder()
                        .behaviors(List.of(VillagerDayFixtures.behavior("fishing")))
                        .chances(List.of(chance(), chance()))
                        .build())
                .build());
        return facts.withDayProgress(VillagerDayFixtures.progressBuilder()
                .planSerial(planSerial)
                .openChances(openChances)
                .build());
    }

}
