package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaTestBundles;
import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.time.TimeOfDay;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static dev.breezes.settlements.application.ui.book.day.VillagerDayPublishState.EVERYTHING;
import static dev.breezes.settlements.application.ui.book.day.VillagerDayPublishState.NOTHING;
import static dev.breezes.settlements.application.ui.book.day.VillagerDayPublishState.PROGRESS;
import static dev.breezes.settlements.application.ui.book.day.VillagerDayPublishState.RECORD;
import static dev.breezes.settlements.application.ui.book.day.VillagerDayPublishState.TOMORROW_PLAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerDayPublishStateTest {

    private static final int VILLAGER_ENTITY_ID = 7;
    private static final long FIRST_CHECK_GAME_TIME = 1_000L;

    // What the villager shows at the next check. Each test changes only the value that makes its case.
    private long gameTime;
    private long lastCheckedGameTime;
    private boolean baby;
    private long calendarDay;
    private int todayPlanSerial;
    private PlanningBundle stagedBundle;
    private int recordVersion;

    private VillagerDayPublishState state;

    @BeforeEach
    void startFromAnOpenedAdultSession() {
        this.gameTime = FIRST_CHECK_GAME_TIME;
        this.baby = false;
        this.calendarDay = 5L;
        this.todayPlanSerial = 3;
        this.stagedBundle = null;
        this.recordVersion = 4;
        this.state = new VillagerDayPublishState(VILLAGER_ENTITY_ID);
        this.state.observedProgressKey.agendaProgressVersion = 2;
        this.state.observedProgressKey.installedRunId = new ForegroundRunId(10L);
        this.state.observedProgressKey.displayNameKey = "behavior.settlements.fishing";
        this.state.observedProgressKey.displayIconId =
                ResourceLocation.fromNamespaceAndPath("minecraft", "fishing_rod");
        this.state.observedProgressKey.recordedActivity = new Object();
        this.state.observedProgressKey.sleeping = false;
        this.state.observedProgressKey.windowBoundariesPassed = 6;
    }

    @Test
    void owesEverything_whenTheSessionOpens() {
        // Arrange
        // A new state is the opened session

        // Act
        int due = this.check();

        // Assert
        assertEquals(EVERYTHING, due);
    }

    @Test
    void owesNothing_whenNothingChangedSinceEverythingWasSent() {
        // Arrange
        this.sendEverything();

        // Act
        int due = this.check();

        // Assert
        assertEquals(NOTHING, due);
    }

    @Test
    void owesEverything_afterAPlanAdoption_andNothingOnceItWasSent() {
        // Arrange
        this.sendEverything();
        this.state.markPlanAdopted();

        // Act
        int dueAfterAdoption = this.check();
        this.state.recordSent(dueAfterAdoption);
        int dueAfterSending = this.check();

        // Assert
        assertEquals(EVERYTHING, dueAfterAdoption);
        assertEquals(NOTHING, dueAfterSending);
    }

    @Test
    void keepsOwingEverything_whileTheAdoptionWasNotSent() {
        // Arrange
        this.sendEverything();
        this.state.markPlanAdopted();
        this.check();

        // Act
        int dueAtTheNextCheck = this.check();

        // Assert
        assertEquals(EVERYTHING, dueAtTheNextCheck);
    }

    @Test
    void isNotCheckDueBeforeTheInterval_andIsAtIt() {
        // Arrange
        this.sendEverything();
        long checkedAt = this.lastCheckedGameTime;

        // Act
        boolean justBefore = this.state.isCheckDue(checkedAt + VillagerDayPublishState.CHECK_INTERVAL_TICKS - 1);
        boolean atTheInterval = this.state.isCheckDue(checkedAt + VillagerDayPublishState.CHECK_INTERVAL_TICKS);

        // Assert
        assertFalse(justBefore);
        assertTrue(atTheInterval);
    }

    @Test
    void isCheckDueAtOnce_afterAPlanAdoption() {
        // Arrange
        this.sendEverything();
        long checkedAt = this.lastCheckedGameTime;
        this.state.markPlanAdopted();

        // Act
        boolean dueAtTheNextTick = this.state.isCheckDue(checkedAt + 1);

        // Assert
        assertTrue(dueAtTheNextTick);
    }

    @Test
    void isNeverCheckDue_onceSendingWasStopped() {
        // Arrange
        this.state.stopSending();

        // Act
        boolean dueAtFirstCheck = this.state.isCheckDue(FIRST_CHECK_GAME_TIME);
        this.state.markPlanAdopted();
        boolean dueAfterAdoption =
                this.state.isCheckDue(FIRST_CHECK_GAME_TIME + 10 * VillagerDayPublishState.CHECK_INTERVAL_TICKS);

        // Assert
        assertFalse(dueAtFirstCheck);
        assertFalse(dueAfterAdoption);
    }

    @Test
    void owesEverything_whenTheCalendarDayChanged() {
        // Arrange
        this.sendEverything();
        this.calendarDay++;

        // Act
        int due = this.check();

        // Assert
        assertEquals(EVERYTHING, due);
    }

    @Test
    void owesEverything_whenTheTodayPlanSerialChanged() {
        // Arrange
        this.sendEverything();
        this.todayPlanSerial++;

        // Act
        int due = this.check();

        // Assert
        assertEquals(EVERYTHING, due);
    }

    @Test
    void owesOnlyTomorrowsPlan_whenTheStagedBundleIsSwappedForAnEqualDistinctOne() {
        // Arrange
        this.stagedBundle = AgendaTestBundles.bundleWithAnchors(0, TimeOfDay.AT_08_00);
        this.sendEverything();
        PlanningBundle equalButDistinct = AgendaTestBundles.bundleWithAnchors(0, TimeOfDay.AT_08_00);
        assertEquals(this.stagedBundle, equalButDistinct);
        assertNotSame(this.stagedBundle, equalButDistinct);
        this.stagedBundle = equalButDistinct;

        // Act
        int due = this.check();

        // Assert
        assertEquals(TOMORROW_PLAN, due);
    }

    @Test
    void owesOnlyTomorrowsPlan_whenABundleGetsStaged() {
        // Arrange
        this.sendEverything();
        this.stagedBundle = AgendaTestBundles.bundleWithAnchors(0, TimeOfDay.AT_08_00);

        // Act
        int due = this.check();

        // Assert
        assertEquals(TOMORROW_PLAN, due);
    }

    @Test
    void owesOnlyProgress_whenTheAgendaProgressVersionChanged() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.agendaProgressVersion++;

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyProgress_whenAnotherRunIsInstalled() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.installedRunId = new ForegroundRunId(11L);

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesNothing_whenTheInstalledRunIdIsAnEqualDistinctObject() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.installedRunId = new ForegroundRunId(10L);

        // Act
        int due = this.check();

        // Assert
        assertEquals(NOTHING, due);
    }

    @Test
    void owesOnlyProgress_whenTheRunIsEndedWithNoneInstalled() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.installedRunId = null;

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyProgress_whenTheRunsDisplayNameKeyChanged() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.displayNameKey = "behavior.settlements.mining";

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyProgress_whenTheRunsDisplayIconChanged() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.displayIconId =
                ResourceLocation.fromNamespaceAndPath("minecraft", "iron_pickaxe");

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyProgress_whenTheRecordedActivityChanged() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.recordedActivity = new Object();

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyProgress_whenTheVillagerFellAsleep() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.sleeping = true;

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyProgress_whenTheClockPassedAWindowBoundary() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.windowBoundariesPassed++;

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyProgress_whenTheClockWasSetBackAcrossAWindowBoundary() {
        // Arrange
        this.sendEverything();
        this.state.observedProgressKey.windowBoundariesPassed--;

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesOnlyTheRecord_whenItsVersionChanged() {
        // Arrange
        this.sendEverything();
        this.recordVersion++;

        // Act
        int due = this.check();

        // Assert
        assertEquals(RECORD, due);
    }

    @Test
    void keepsOwingAPacketThatWasNotSent_whenOnlyAnotherOneWas() {
        // Arrange
        this.sendEverything();
        this.recordVersion++;
        this.state.observedProgressKey.sleeping = true;
        this.check();
        this.state.recordSent(RECORD);

        // Act
        int due = this.check();

        // Assert
        assertEquals(PROGRESS, due);
    }

    @Test
    void owesNothingToABaby_evenWhenEverythingChanged() {
        // Arrange
        this.sendEverything();
        this.baby = true;
        this.calendarDay++;
        this.todayPlanSerial++;
        this.recordVersion++;
        this.state.observedProgressKey.sleeping = true;

        // Act
        int due = this.check();

        // Assert
        assertEquals(NOTHING, due);
    }

    @Test
    void owesEverything_whenTheVillagerTurnsAdultAfterEverythingWasSent() {
        // Arrange
        this.sendEverything();
        this.baby = true;
        this.check();
        this.baby = false;

        // Act
        int due = this.check();

        // Assert
        assertEquals(EVERYTHING, due);
    }

    @Test
    void owesEverything_whenTheVillagerWasABabyAtOpenAndTurnsAdult() {
        // Arrange
        this.baby = true;
        this.check();
        this.baby = false;

        // Act
        int due = this.check();

        // Assert
        assertEquals(EVERYTHING, due);
    }

    private int check() {
        int due = this.state.dueSends(this.gameTime, this.baby, this.calendarDay, this.todayPlanSerial,
                this.stagedBundle, this.recordVersion);
        this.lastCheckedGameTime = this.gameTime;
        this.gameTime += VillagerDayPublishState.CHECK_INTERVAL_TICKS;
        return due;
    }

    private void sendEverything() {
        this.state.recordSent(this.check());
    }

}
