package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether a rebuilt agenda keeps the reader's place or starts again, which the row list decides by the equality of
 * its scroll identity with the list before it.
 */
class DayAgendaPageScrollIdentityTest {

    private static final int PLAN_SERIAL = 3;
    private static final long NEW_DAY = VillagerDayFixtures.DAY + 1;

    @Test
    void today_resendOfTheSamePlanProgressAndRecord_keepsThePlace() {
        // Arrange
        VillagerBookFacts first = todayFacts(PLAN_SERIAL, true, true);
        VillagerBookFacts resent = todayFacts(PLAN_SERIAL, true, true);

        // Act & Assert
        assertTrue(keepsPlace(first, resent));
    }

    @Test
    void today_recordArrivingAfterProgress_keepsThePlace() {
        assertTrue(keepsPlace(todayFacts(PLAN_SERIAL, true, false), todayFacts(PLAN_SERIAL, true, true)));
    }

    @Test
    void today_progressArrivingAfterItsPlan_takesTheInitialScroll() {
        assertFalse(keepsPlace(todayFacts(PLAN_SERIAL, false, false), todayFacts(PLAN_SERIAL, true, false)));
    }

    @Test
    void today_aNewPlanSerial_takesTheInitialScroll() {
        assertFalse(keepsPlace(todayFacts(PLAN_SERIAL, true, true), todayFacts(PLAN_SERIAL + 1, true, true)));
    }

    @Test
    void today_withoutAPlan_aResendOfTheSameDaysRecord_keepsThePlace() {
        assertTrue(keepsPlace(noPlanFacts(VillagerDayFixtures.DAY), noPlanFacts(VillagerDayFixtures.DAY)));
    }

    @Test
    void today_withoutAPlan_aNewDaysRecord_takesTheInitialScroll() {
        assertFalse(keepsPlace(noPlanFacts(VillagerDayFixtures.DAY), noPlanFacts(NEW_DAY)));
    }

    @Test
    void today_withoutAPlan_aRecordArrivingAfterNone_takesTheInitialScroll() {
        assertFalse(keepsPlace(noPlanFacts(null), noPlanFacts(VillagerDayFixtures.DAY)));
    }

    private static boolean keepsPlace(VillagerBookFacts before, VillagerBookFacts after) {
        return TodayAgendaPageTreeBuilder.scrollIdentityOf(before)
                .equals(TodayAgendaPageTreeBuilder.scrollIdentityOf(after));
    }

    private static VillagerBookFacts todayFacts(int planSerial, boolean progress, boolean record) {
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(planSerial)
                .plan(VillagerDayFixtures.planBuilder().build())
                .build());
        if (progress) {
            facts = facts.withDayProgress(VillagerDayFixtures.progressBuilder().planSerial(planSerial).build());
        }
        if (record) {
            facts = facts.withDayRecord(VillagerDayFixtures.recordBuilder().planSerial(planSerial).build());
        }
        return facts;
    }

    /**
     * Today's facts when no plan is installed, holding a record of the given day or none.
     */
    private static VillagerBookFacts noPlanFacts(@Nullable Long recordCalendarDay) {
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(0)
                .plan(null)
                .build());
        if (recordCalendarDay == null) {
            return facts;
        }
        return facts.withDayRecord(VillagerDayFixtures.recordBuilder()
                .planSerial(0)
                .calendarDay(recordCalendarDay)
                .build());
    }

}
