package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.schedule.BackgroundActivityRhythm;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.blockWithIntention;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The test rhythm is IDLE until 09:00, WORK until 15:00, and MEET after, within the bundle's exact waking window.
 */
class AgendaBackgroundActivityTest {

    private static final long GAME_TIME = 1_000L;
    // Moves the exact wake from 07:00 to 06:24 and the exact bedtime from 21:00 to 20:24
    private static final GameTicks EARLY_BIRD_OFFSET = GameTicks.of(-600);

    private final AgendaExecutionState state = new AgendaExecutionState(new Random(1));

    @Test
    void reportsNothing_whenNoAgendaIsInstalled() {
        // Act, Assert
        assertFalse(this.state.hasInstalledAgenda());
        assertFalse(this.state.isWithinWakingWindow(at(TimeOfDay.AT_12_00)));
        assertNull(this.state.backgroundActivityAt(at(TimeOfDay.AT_12_00)));
    }

    @Test
    void wakingWindow_includesTheWake_andExcludesTheBedtime() {
        // Arrange
        this.install(AgendaTestBundles.bundleOf(blockWithIntention(TimeOfDay.AT_08_00, null)));

        // Act, Assert
        assertTrue(this.state.hasInstalledAgenda());
        assertFalse(this.state.isWithinWakingWindow(at(TimeOfDay.AT_07_00) - 1));
        assertTrue(this.state.isWithinWakingWindow(at(TimeOfDay.AT_07_00)));
        assertTrue(this.state.isWithinWakingWindow(at(TimeOfDay.AT_21_00) - 1));
        assertFalse(this.state.isWithinWakingWindow(at(TimeOfDay.AT_21_00)));
    }

    @Test
    void wakingWindow_followsTheExactWakeAndBedtime_notTheNominalOnes() {
        // Arrange
        this.install(AgendaTestBundles.bundleWithSleepOffset(EARLY_BIRD_OFFSET, blockWithIntention(TimeOfDay.AT_08_00, null)));
        long exactWake = at(TimeOfDay.AT_07_00) + EARLY_BIRD_OFFSET.getTicksAsInt();
        long exactBedtime = at(TimeOfDay.AT_21_00) + EARLY_BIRD_OFFSET.getTicksAsInt();

        // Act, Assert
        assertTrue(this.state.isWithinWakingWindow(exactWake));
        assertFalse(this.state.isWithinWakingWindow(exactWake - 1));
        assertTrue(this.state.isWithinWakingWindow(exactBedtime - 1));
        assertFalse(this.state.isWithinWakingWindow(exactBedtime));
    }

    @Test
    void background_isTheBlockIntention_whenTheBlockNamesOne() {
        // Arrange
        this.install(AgendaTestBundles.bundleOf(blockWithIntention(TimeOfDay.AT_10_00, BackgroundActivity.REST)));

        // Act
        BackgroundActivity background = this.state.backgroundActivityAt(at(TimeOfDay.AT_11_00));

        // Assert
        assertEquals(BackgroundActivity.REST, background);
    }

    @Test
    void background_isTheRhythm_whenTheBlockNamesNoIntention() {
        // Arrange
        this.install(AgendaTestBundles.bundleOf(blockWithIntention(TimeOfDay.AT_10_00, null)));

        // Act
        BackgroundActivity background = this.state.backgroundActivityAt(at(TimeOfDay.AT_11_00));

        // Assert
        assertEquals(BackgroundActivity.WORK, background);
    }

    @Test
    void background_changesWithTheRhythmStretches_halfOpenAtTheirBoundaries() {
        // Arrange
        this.install(AgendaTestBundles.bundleOf(blockWithIntention(TimeOfDay.AT_08_00, null)));

        // Act, Assert
        assertEquals(BackgroundActivity.IDLE, this.state.backgroundActivityAt(at(TimeOfDay.AT_09_00) - 1));
        assertEquals(BackgroundActivity.WORK, this.state.backgroundActivityAt(at(TimeOfDay.AT_09_00)));
        assertEquals(BackgroundActivity.WORK, this.state.backgroundActivityAt(at(TimeOfDay.AT_15_00) - 1));
        assertEquals(BackgroundActivity.MEET, this.state.backgroundActivityAt(at(TimeOfDay.AT_15_00)));
    }

    @Test
    void background_switchesToTheNextBlockExactlyAtItsAnchor() {
        // Arrange
        this.install(AgendaTestBundles.bundleOf(
                blockWithIntention(TimeOfDay.AT_08_00, BackgroundActivity.REST),
                blockWithIntention(TimeOfDay.AT_10_00, null)));

        // Act, Assert
        assertEquals(BackgroundActivity.REST, this.state.backgroundActivityAt(at(TimeOfDay.AT_10_00) - 1));
        assertEquals(BackgroundActivity.WORK, this.state.backgroundActivityAt(at(TimeOfDay.AT_10_00)));
    }

    @Test
    void background_doesNotCarryAnIntentionIntoALaterBlockThatNamesNone() {
        // Arrange
        this.install(AgendaTestBundles.bundleOf(
                blockWithIntention(TimeOfDay.AT_08_00, BackgroundActivity.REST),
                blockWithIntention(TimeOfDay.AT_10_00, null)));

        // Act
        BackgroundActivity background = this.state.backgroundActivityAt(at(TimeOfDay.AT_16_00));

        // Assert
        assertEquals(BackgroundActivity.MEET, background);
    }

    @Test
    void background_isTheRhythm_beforeTheFirstAnchor() {
        // Arrange
        this.install(AgendaTestBundles.bundleOf(blockWithIntention(TimeOfDay.AT_12_00, BackgroundActivity.REST)));

        // Act
        BackgroundActivity background = this.state.backgroundActivityAt(at(TimeOfDay.AT_10_00));

        // Assert
        assertEquals(BackgroundActivity.WORK, background);
    }

    @Test
    void background_isTheIntentionOfABlockAnchoredBeforeTheExactWake_fromTheWakeOn() {
        // Arrange
        this.install(AgendaTestBundles.bundleWithSleepOffset(EARLY_BIRD_OFFSET,
                blockWithIntention(TimeOfDay.AT_06_00, BackgroundActivity.REST),
                blockWithIntention(TimeOfDay.AT_10_00, null)));
        long exactWake = at(TimeOfDay.AT_07_00) + EARLY_BIRD_OFFSET.getTicksAsInt();

        // Act, Assert
        assertEquals(BackgroundActivity.REST, this.state.backgroundActivityAt(exactWake));
        assertEquals(BackgroundActivity.REST, this.state.backgroundActivityAt(at(TimeOfDay.AT_10_00) - 1));
    }

    @Test
    void background_answersByTheMoment_forBlocksSkippedAtInstall() {
        // Arrange
        PlanningBundle bundle = AgendaTestBundles.bundleOf(
                blockWithIntention(TimeOfDay.AT_08_00, BackgroundActivity.REST),
                blockWithIntention(TimeOfDay.AT_10_00, null));
        this.state.install(bundle, new FixedDurationBehaviorCatalog(), AgendaTestBundles.rhythmOf(bundle),
                AgendaTestBundles.MINIMUM_BREAK, GAME_TIME, at(TimeOfDay.AT_16_00));

        // Act
        BackgroundActivity background = this.state.backgroundActivityAt(at(TimeOfDay.AT_09_00));

        // Assert
        assertEquals(BackgroundActivity.REST, background);
    }

    @Test
    void install_usesTheRhythmGiven_replacingTheEarlierAgendasRhythm() {
        // Arrange
        PlanningBundle bundle = AgendaTestBundles.bundleOf(blockWithIntention(TimeOfDay.AT_08_00, null));
        this.install(bundle);
        this.state.install(bundle, new FixedDurationBehaviorCatalog(),
                AgendaTestBundles.rhythmOf(bundle, TimeOfDay.AT_11_00, TimeOfDay.AT_12_00), AgendaTestBundles.MINIMUM_BREAK,
                GAME_TIME, at(TimeOfDay.AT_08_00));

        // Act, Assert
        assertEquals(BackgroundActivity.IDLE, this.state.backgroundActivityAt(at(TimeOfDay.AT_10_00)));
    }

    @Test
    void install_refusesARhythmOverADifferentWakingWindow() {
        // Arrange
        PlanningBundle bundle = AgendaTestBundles.bundleOf(blockWithIntention(TimeOfDay.AT_08_00, null));
        PlanningBundle shiftedBundle = AgendaTestBundles.bundleWithSleepOffset(EARLY_BIRD_OFFSET, blockWithIntention(TimeOfDay.AT_08_00, null));
        BackgroundActivityRhythm shiftedRhythm = AgendaTestBundles.rhythmOf(shiftedBundle);

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> this.state.install(bundle, new FixedDurationBehaviorCatalog(),
                shiftedRhythm, AgendaTestBundles.MINIMUM_BREAK, GAME_TIME, at(TimeOfDay.AT_08_00)));
    }

    private void install(PlanningBundle bundle) {
        this.state.install(bundle, new FixedDurationBehaviorCatalog(), AgendaTestBundles.rhythmOf(bundle),
                AgendaTestBundles.MINIMUM_BREAK, GAME_TIME, at(TimeOfDay.AT_08_00));
    }

}
