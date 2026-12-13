package dev.breezes.settlements.application.ai.agenda;

import dev.breezes.settlements.application.ai.execution.EndedForegroundRun;
import dev.breezes.settlements.application.ai.execution.ForegroundActionProposal;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.planning.AgendaBlock;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFilling;
import dev.breezes.settlements.domain.ai.planning.PlanningBundle;
import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationArguments;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.annotation.Nullable;
import java.util.List;

import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.at;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.blockAt;
import static dev.breezes.settlements.application.ai.agenda.AgendaTestBundles.bundleOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgendaGapFillingTest {

    private static final long START_GAME_TIME = 50_000L;
    private static final CivilDateTime STARTED_AT = new CivilDateTime(at(TimeOfDay.AT_08_00));
    private static final ClockTicks BREAK = AgendaTestBundles.MINIMUM_BREAK;
    private static final long BREAK_TICKS = BREAK.getTicks();
    // Far beyond the break and any extra skip pause, for tests with a frozen civil clock.
    private static final long FAR_GAME_TICKS = 100_000L;

    private static final long BLOCK_START = at(TimeOfDay.AT_08_00);
    // A single block at 08:00 ends at the exact bedtime.
    private static final long BLOCK_LENGTH = at(TimeOfDay.AT_21_00) - BLOCK_START;

    private static final int QUICK_ESTIMATE = 400;
    private static final int MEDIUM_ESTIMATE = 600;
    private static final int SLOW_ESTIMATE = 800;
    private static final BehaviorInvocation QUICK = behavior(BehaviorKey.FISHING);
    private static final BehaviorInvocation MEDIUM = behavior(BehaviorKey.PET_ANIMAL);
    private static final BehaviorInvocation SLOW = behavior(BehaviorKey.EAT_FOOD);
    // Its estimated duration exceeds every test block's available time.
    private static final BehaviorInvocation NEVER_FITS = behavior(BehaviorKey.BLAST_ORE);
    private static final BehaviorInvocation UNDESCRIBED = behavior(BehaviorKey.WALK_DOG);
    private static final BehaviorInvocation GIFT = behavior(BehaviorKey.DONATE_EMERALDS);
    private static final AmbientInvocation LONG_AMBIENT = new AmbientInvocation("", 60);
    private static final long LONG_AMBIENT_TICKS = LONG_AMBIENT.minimumDuration().getTicks();

    private final ScriptedRandom random = ScriptedRandom.alwaysLowest();
    private final AgendaExecutionState state = new AgendaExecutionState(this.random);

    // ---- when filler runs ----

    @Test
    void offersFillerOnlyAfterTheBlockActionFinishes() {
        // Arrange
        this.installRepeating(GIFT, MEDIUM);
        ForegroundActionProposal.Planned authored = this.propose(0);
        authored.occurrence().reportAttemptStarted(game(0), STARTED_AT);
        this.state.advanceBlocksAndPauses(game(10), day(10), ExecutionOrigin.PLANNED_BLOCK_ACTION, null, false);
        ForegroundActionProposal.Planned whileAuthoredRuns = this.state.nextProposal(game(10), day(10),
                ExecutionOrigin.PLANNED_BLOCK_ACTION, null, true);
        EndedForegroundRun authoredEnded = complete(authored, 0, 100);

        // Act
        ForegroundActionProposal.Planned filler = this.propose(100 + BREAK_TICKS, authoredEnded);

        // Assert
        assertEquals(ExecutionOrigin.PLANNED_BLOCK_ACTION, authored.origin());
        assertEquals(BehaviorKey.DONATE_EMERALDS, authored.behaviorKey());
        assertNull(whileAuthoredRuns);
        assertNotNull(filler);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, filler.origin());
        assertEquals(BehaviorKey.PET_ANIMAL, filler.behaviorKey());
    }

    @Test
    void offersFillerFromActivation_whenTheBlockHasNoAction() {
        // Arrange
        this.installRepeating(null, MEDIUM);

        // Act
        ForegroundActionProposal.Planned filler = this.propose(0);

        // Assert
        assertNotNull(filler);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, filler.origin());
    }

    @Test
    void offersNothing_whenFillingIsAmbient() {
        // Arrange
        this.install(block(new AgendaGapFilling.AmbientFilling(), GIFT));
        ForegroundActionProposal.Planned authored = this.propose(0);
        EndedForegroundRun authoredEnded = complete(authored, 0, 100);

        // Act
        ForegroundActionProposal.Planned afterAction = this.propose(100 + BREAK_TICKS, authoredEnded);
        ForegroundActionProposal.Planned muchLater = this.propose(FAR_GAME_TICKS, 5_000);

        // Assert
        assertNotNull(authored);
        assertNull(afterAction);
        assertNull(muchLater);
    }

    @Test
    void makesNoActionDue_forFiller() {
        // Arrange
        this.installRepeating(null, MEDIUM);

        // Act
        this.propose(0);

        // Assert
        assertFalse(this.state.isBlockActionDue(day(0), true));
    }

    // ---- repeat sequence ----

    @Test
    void repeatsTheSequenceInOrder_andWrapsAfterTheLastEntry() {
        // Arrange
        this.installRepeating(null, QUICK, MEDIUM);
        ForegroundActionProposal.Planned first = this.propose(0);
        EndedForegroundRun firstEnded = complete(first, 0, 50);
        ForegroundActionProposal.Planned second = this.propose(50 + BREAK_TICKS, firstEnded);
        EndedForegroundRun secondEnded = complete(second, 50 + BREAK_TICKS, 100 + BREAK_TICKS);

        // Act
        ForegroundActionProposal.Planned third = this.propose(100 + 2 * BREAK_TICKS, secondEnded);

        // Assert
        assertEquals(BehaviorKey.FISHING, first.behaviorKey());
        assertEquals(BehaviorKey.PET_ANIMAL, second.behaviorKey());
        assertEquals(BehaviorKey.FISHING, third.behaviorKey());
        assertNotSame(first.occurrence(), third.occurrence());
    }

    @Test
    void keepsTheRemainingOrder_whenAnEntryFailsToStart() {
        // Arrange
        this.installRepeating(null, QUICK, MEDIUM, SLOW);
        ForegroundActionProposal.Planned failing = this.propose(0);
        failing.occurrence().reportAttemptEnded(endedOutcome(failing, ExecutionEndingReason.PRECONDITIONS_FAILED), game(10));

        // Act
        ForegroundActionProposal.Planned second = this.propose(FAR_GAME_TICKS, 0);
        EndedForegroundRun secondEnded = complete(second, FAR_GAME_TICKS, FAR_GAME_TICKS + 50);
        ForegroundActionProposal.Planned third = this.propose(FAR_GAME_TICKS + 50 + BREAK_TICKS, 0, secondEnded);
        EndedForegroundRun thirdEnded = complete(third, FAR_GAME_TICKS + 50 + BREAK_TICKS, FAR_GAME_TICKS + 100 + BREAK_TICKS);
        ForegroundActionProposal.Planned wrapped = this.propose(FAR_GAME_TICKS + 100 + 2 * BREAK_TICKS, 0, thirdEnded);

        // Assert
        assertEquals(BehaviorKey.PET_ANIMAL, second.behaviorKey());
        assertEquals(BehaviorKey.EAT_FOOD, third.behaviorKey());
        assertEquals(BehaviorKey.FISHING, wrapped.behaviorKey());
    }

    @Test
    void waitsTheMinimumBreak_afterAFillerRunCompletes() {
        // Arrange
        this.installRepeating(null, QUICK, MEDIUM);
        ForegroundActionProposal.Planned first = this.propose(0);
        EndedForegroundRun ended = complete(first, 0, 50);

        // Act
        ForegroundActionProposal.Planned atBreakEnd = this.propose(50 + BREAK_TICKS - 1, ended);
        ForegroundActionProposal.Planned afterBreak = this.propose(50 + BREAK_TICKS, ended);

        // Assert
        assertNull(atBreakEnd);
        assertNotNull(afterBreak);
    }

    @Test
    void advancesTheCycle_whenAStartedEntryIsInterrupted() {
        // Arrange
        this.installRepeating(null, QUICK, MEDIUM);
        ForegroundActionProposal.Planned first = this.propose(0);
        first.occurrence().reportAttemptStarted(game(0), STARTED_AT);
        first.occurrence().reportAttemptEnded(endedOutcome(first, ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION), game(30));
        EndedForegroundRun ended = new EndedForegroundRun(ExecutionOrigin.PLANNED_GAP_FILLING, game(0), game(30));

        // Act
        ForegroundActionProposal.Planned next = this.propose(30 + BREAK_TICKS, ended);

        // Assert
        assertEquals(BehaviorKey.PET_ANIMAL, next.behaviorKey());
    }

    // ---- skip pause ----

    @Test
    void pausesLongerThanTheMinimumBreak_afterAFailedFillerStart() {
        // Arrange
        this.installRepeating(null, QUICK, MEDIUM);
        ForegroundActionProposal.Planned failing = this.propose(0);
        failing.occurrence().reportAttemptEnded(endedOutcome(failing, ExecutionEndingReason.PRECONDITIONS_FAILED), game(10));

        // Act
        ForegroundActionProposal.Planned atMinimumBreak = this.propose(10 + BREAK_TICKS, 0);
        ForegroundActionProposal.Planned muchLater = this.propose(10 + FAR_GAME_TICKS, 0);

        // Assert
        assertNull(atMinimumBreak);
        assertNotNull(muchLater);
    }

    @Test
    void pausesLonger_whenTheRandomExtraIsLarger() {
        // Arrange
        long shortestResume = this.resumeGameOffsetAfterFailedStart(ScriptedRandom.alwaysLowest());
        long longestResume = this.resumeGameOffsetAfterFailedStart(ScriptedRandom.alwaysHighest());

        // Assert
        assertTrue(shortestResume > 10 + BREAK_TICKS, "pause outlasts the minimum break");
        assertTrue(longestResume > shortestResume, "a larger draw pauses longer");
    }

    @Test
    void doesNotReevaluateOnTheNextTick_afterANonFittingEntryIsSkipped() {
        // Arrange
        this.installRepeating(null, NEVER_FITS, QUICK);

        // Act
        ForegroundActionProposal.Planned atSkip = this.propose(0);
        ForegroundActionProposal.Planned nextTick = this.propose(1);
        ForegroundActionProposal.Planned afterPause = this.propose(FAR_GAME_TICKS, 1);

        // Assert
        assertNull(atSkip);
        assertNull(nextTick);
        assertNotNull(afterPause);
        assertEquals(BehaviorKey.FISHING, afterPause.behaviorKey());
    }

    @Test
    void doesNotReevaluate_whenEveryRepeatedEntryFailsToStart() {
        // Arrange
        this.installRepeating(null, QUICK);
        ForegroundActionProposal.Planned first = this.propose(0);
        first.occurrence().reportAttemptEnded(endedOutcome(first, ExecutionEndingReason.PRECONDITIONS_FAILED), game(0));

        // Act
        ForegroundActionProposal.Planned nextTick = this.propose(1);

        // Assert
        assertNull(nextTick);
    }

    // ---- fit check ----

    @Test
    void doesNotFitCheckTheBlockAction() {
        // Arrange
        this.install(block(new AgendaGapFilling.AmbientFilling(), NEVER_FITS));

        // Act
        ForegroundActionProposal.Planned authored = this.propose(0);

        // Assert
        assertNotNull(authored);
        assertEquals(BehaviorKey.BLAST_ORE, authored.behaviorKey());
    }

    @Test
    void offersAnEntry_whenItsEstimateEndsExactlyAtTheBlockEnd() {
        // Arrange
        this.installRepeating(null, QUICK);

        // Act
        ForegroundActionProposal.Planned proposal = this.propose(BLOCK_LENGTH - QUICK_ESTIMATE);

        // Assert
        assertNotNull(proposal);
    }

    @Test
    void skipsAnEntry_whenItsEstimateEndsAfterTheBlockEnd() {
        // Arrange
        this.installRepeating(null, QUICK);

        // Act
        ForegroundActionProposal.Planned proposal = this.propose(BLOCK_LENGTH - QUICK_ESTIMATE + 1);

        // Assert
        assertNull(proposal);
    }

    @Test
    void offersAnEntry_whenItEndsExactlyAtTheNextAnchor() {
        // Arrange
        long untilNextAnchor = this.installQuickFillerBlockEndingAtTenOClock();

        // Act
        ForegroundActionProposal.Planned proposal = this.propose(untilNextAnchor - QUICK_ESTIMATE);

        // Assert
        assertNotNull(proposal);
    }

    @Test
    void skipsAnEntry_whenItWouldEndAfterTheNextAnchor() {
        // Arrange
        long untilNextAnchor = this.installQuickFillerBlockEndingAtTenOClock();

        // Act
        ForegroundActionProposal.Planned proposal = this.propose(untilNextAnchor - QUICK_ESTIMATE + 1);

        // Assert
        assertNull(proposal);
    }

    @Test
    void offersAnUndescribedBehaviorWithoutAFitCheck() {
        // Arrange
        this.installRepeating(null, UNDESCRIBED);

        // Act
        ForegroundActionProposal.Planned proposal = this.propose(BLOCK_LENGTH - 1);

        // Assert
        assertNotNull(proposal);
        assertEquals(BehaviorKey.WALK_DOG, proposal.behaviorKey());
    }

    @Test
    void treatsAMissingCatalogRejection_asAFailedStart() {
        // Arrange
        this.installRepeating(null, UNDESCRIBED, QUICK);
        ForegroundActionProposal.Planned undescribed = this.propose(0);
        undescribed.occurrence().reportAttemptEnded(endedOutcome(undescribed, ExecutionEndingReason.MISSING_FROM_CATALOG), game(0));

        // Act
        ForegroundActionProposal.Planned nextTick = this.propose(1);
        ForegroundActionProposal.Planned afterPause = this.propose(FAR_GAME_TICKS, 1);

        // Assert
        assertNull(nextTick);
        assertEquals(BehaviorKey.FISHING, afterPause.behaviorKey());
    }

    // ---- held pick ----

    @Test
    void returnsTheSamePick_untilItsOccurrenceReports() {
        // Arrange
        this.installRepeating(null, QUICK, MEDIUM);

        // Act
        ForegroundActionProposal.Planned first = this.propose(0);
        ForegroundActionProposal.Planned second = this.propose(5);

        // Assert
        assertNotNull(first);
        assertSame(first, second);
    }

    @Test
    void doesNotRedrawWeights_whileAPickIsHeld() {
        // Arrange
        this.installWeighted(List.of(choice(2, QUICK), choice(3, MEDIUM)));
        ForegroundActionProposal.Planned first = this.propose(0);
        int drawsAfterPick = this.random.drawCount();

        // Act
        ForegroundActionProposal.Planned second = this.propose(5);

        // Assert
        assertSame(first, second);
        assertEquals(drawsAfterPick, this.random.drawCount());
    }

    @Test
    void dropsAHeldPickAsASkip_whenItNoLongerFits() {
        // Arrange
        this.installRepeating(null, QUICK, UNDESCRIBED);
        ForegroundActionProposal.Planned held = this.propose(0);
        long dayWhereQuickNoLongerFits = BLOCK_LENGTH - QUICK_ESTIMATE + 1;

        // Act
        ForegroundActionProposal.Planned atDrop = this.propose(5, dayWhereQuickNoLongerFits);
        ForegroundActionProposal.Planned nextTick = this.propose(6, dayWhereQuickNoLongerFits);
        ForegroundActionProposal.Planned afterPause = this.propose(FAR_GAME_TICKS, dayWhereQuickNoLongerFits);

        // Assert
        assertNotNull(held);
        assertNull(atDrop);
        assertNull(nextTick);
        assertNotNull(afterPause);
        assertEquals(BehaviorKey.WALK_DOG, afterPause.behaviorKey());
    }

    @Test
    void ignoresReportsFromADroppedPick() {
        // Arrange
        this.installRepeating(null, QUICK, UNDESCRIBED);
        ForegroundActionProposal.Planned dropped = this.propose(0);
        long staleDay = BLOCK_LENGTH - QUICK_ESTIMATE + 1;
        this.propose(5, staleDay);
        ForegroundActionProposal.Planned current = this.propose(FAR_GAME_TICKS, staleDay);

        // Act
        dropped.occurrence().reportAttemptStarted(game(FAR_GAME_TICKS), STARTED_AT);
        dropped.occurrence().reportAttemptEnded(endedOutcome(dropped, ExecutionEndingReason.PRECONDITIONS_FAILED), game(FAR_GAME_TICKS));
        ForegroundActionProposal.Planned afterStaleReports = this.propose(FAR_GAME_TICKS + 1, staleDay);

        // Assert
        assertSame(current, afterStaleReports);
    }

    @Test
    void ignoresReportsFromAnAgendaThatWasReplaced() {
        // Arrange
        this.installRepeating(null, QUICK);
        ForegroundActionProposal.Planned replacedPick = this.propose(0);
        this.installRepeating(null, QUICK);
        ForegroundActionProposal.Planned current = this.propose(0);

        // Act
        replacedPick.occurrence().reportAttemptEnded(endedOutcome(replacedPick, ExecutionEndingReason.PRECONDITIONS_FAILED), game(0));
        ForegroundActionProposal.Planned afterStaleReport = this.propose(1);

        // Assert
        assertSame(current, afterStaleReport);
    }

    @Test
    void dropsAnUnstartedPickWithoutAnOutcome_whenTheBlockEnds() {
        // Arrange
        this.installRepeating(null, QUICK);
        this.propose(0);

        // Act
        this.state.advanceBlocksAndPauses(game(10), day(BLOCK_LENGTH), null, null, false);

        // Assert
        assertTrue(this.state.takeExpiredActions().isEmpty());
    }

    // ---- weighted random ----

    @ParameterizedTest
    @CsvSource({"0,true", "2,true", "3,false"})
    void mapsTheDrawToTheChoiceWhoseWeightRangeHoldsIt(int draw, boolean expectsFirstChoice) {
        // Arrange: weights 3 and 1 give a total of 4, so draws 0-2 select the first choice and 3 the second
        this.random.drawing(4, draw);
        this.installWeighted(List.of(choice(3, QUICK), choice(1, MEDIUM)));

        // Act
        ForegroundActionProposal.Planned pick = this.propose(0);

        // Assert
        assertEquals(expectsFirstChoice ? BehaviorKey.FISHING : BehaviorKey.PET_ANIMAL, pick.behaviorKey());
    }

    @Test
    void picksOnlyAmongChoicesThatFit() {
        // Arrange: a draw that would land in the large non-fitting weight if it were counted
        AgendaExecutionState highestDrawState = new AgendaExecutionState(ScriptedRandom.alwaysHighest());
        PlanningBundle highestDrawBundle = bundleOf(block(new AgendaGapFilling.WeightedRandomFilling(
                List.of(choice(1, QUICK), choice(99, NEVER_FITS)))));
        highestDrawState.install(highestDrawBundle, catalog(), AgendaTestBundles.rhythmOf(highestDrawBundle), BREAK, START_GAME_TIME, BLOCK_START);

        // Act
        highestDrawState.advanceBlocksAndPauses(START_GAME_TIME, BLOCK_START, null, null, false);
        ForegroundActionProposal.Planned pick = highestDrawState.nextProposal(START_GAME_TIME, BLOCK_START, null, null, true);

        // Assert
        assertNotNull(pick);
        assertEquals(BehaviorKey.FISHING, pick.behaviorKey());
    }

    @Test
    void doesNotDraw_whenNoChoiceFits_andRetriesOnlyAfterThePause() {
        // Arrange
        this.installWeighted(List.of(choice(1, NEVER_FITS), choice(2, NEVER_FITS)));
        ForegroundActionProposal.Planned atEvaluation = this.propose(0);
        int drawsAfterEvaluation = this.random.drawCount();

        // Act
        ForegroundActionProposal.Planned nextTick = this.propose(1);
        int drawsAfterNextTick = this.random.drawCount();
        ForegroundActionProposal.Planned afterPause = this.propose(FAR_GAME_TICKS, 1);
        int drawsAfterPause = this.random.drawCount();

        // Assert
        assertNull(atEvaluation);
        assertNull(nextTick);
        assertNull(afterPause);
        assertEquals(drawsAfterEvaluation, drawsAfterNextTick, "the pause blocks re-evaluation");
        assertTrue(drawsAfterPause > drawsAfterNextTick, "a later evaluation does run");
    }

    @Test
    void drawsAfresh_afterAPickFailsToStart() {
        // Arrange
        this.random.drawing(2, 0, 1);
        this.installWeighted(List.of(choice(1, QUICK), choice(1, MEDIUM)));
        ForegroundActionProposal.Planned failing = this.propose(0);
        failing.occurrence().reportAttemptEnded(endedOutcome(failing, ExecutionEndingReason.PRECONDITIONS_FAILED), game(10));

        // Act
        ForegroundActionProposal.Planned nextTick = this.propose(11, 0);
        ForegroundActionProposal.Planned afterPause = this.propose(FAR_GAME_TICKS, 0);

        // Assert
        assertEquals(BehaviorKey.FISHING, failing.behaviorKey());
        assertNull(nextTick);
        assertEquals(BehaviorKey.PET_ANIMAL, afterPause.behaviorKey());
    }

    // ---- ambient entries ----

    @Test
    void beginsAnAmbientPauseAtEvaluation_andOffersTheNextEntryWhenItEnds() {
        // Arrange
        this.installRepeating(null, LONG_AMBIENT, QUICK);
        long evaluatedAt = 300;

        // Act
        ForegroundActionProposal.Planned atEvaluation = this.propose(evaluatedAt);
        ForegroundActionProposal.Planned justBeforeEnd = this.propose(evaluatedAt + LONG_AMBIENT_TICKS - 1);
        ForegroundActionProposal.Planned atEnd = this.propose(evaluatedAt + LONG_AMBIENT_TICKS);

        // Assert
        assertNull(atEvaluation);
        assertNull(justBeforeEnd);
        assertNotNull(atEnd);
        assertEquals(BehaviorKey.FISHING, atEnd.behaviorKey());
    }

    @Test
    void doesNotExtendAnAmbientPause_whenObservedLate() {
        // Arrange
        this.installRepeating(null, LONG_AMBIENT, QUICK);
        this.propose(0);

        // Act
        ForegroundActionProposal.Planned observedLate = this.propose(LONG_AMBIENT_TICKS + 500);

        // Assert
        assertNotNull(observedLate);
        assertEquals(BehaviorKey.FISHING, observedLate.behaviorKey());
    }

    @Test
    void addsNoBreak_afterAnAmbientPauseEnds() {
        // Arrange
        this.installRepeating(null, LONG_AMBIENT, QUICK);
        this.propose(0);

        // Act
        ForegroundActionProposal.Planned atEnd = this.propose(LONG_AMBIENT_TICKS);

        // Assert
        assertNotNull(atEnd);
    }

    @Test
    void offersAnAmbientEntry_whenItsMinimumDurationEndsExactlyAtTheBlockEnd() {
        // Arrange
        this.installRepeating(null, LONG_AMBIENT, QUICK);
        long day = BLOCK_LENGTH - LONG_AMBIENT_TICKS;
        this.propose(0, day);

        // Act
        ForegroundActionProposal.Planned afterPause = this.propose(LONG_AMBIENT_TICKS, day);

        // Assert
        assertNotNull(afterPause);
        assertEquals(BehaviorKey.FISHING, afterPause.behaviorKey());
    }

    @Test
    void skipsAnAmbientEntry_whenItsMinimumDurationEndsAfterTheBlockEnd() {
        // Arrange
        this.installRepeating(null, LONG_AMBIENT, QUICK);
        long day = BLOCK_LENGTH - LONG_AMBIENT_TICKS + 1;

        // Act
        ForegroundActionProposal.Planned atSkip = this.propose(0, day);
        ForegroundActionProposal.Planned nextTick = this.propose(1, day);
        ForegroundActionProposal.Planned afterPause = this.propose(FAR_GAME_TICKS, day);

        // Assert
        assertNull(atSkip);
        assertNull(nextTick);
        assertEquals(BehaviorKey.FISHING, afterPause.behaviorKey());
    }

    @Test
    void endsAnAmbientPauseWithItsBlock() {
        // Arrange
        AgendaBlock first = block(new AgendaGapFilling.RepeatSequenceFilling(List.of(LONG_AMBIENT)));
        AgendaBlock second = blockAt(TimeOfDay.AT_10_00).action(GIFT).build();
        this.install(first, second);
        this.propose(0);

        // Act
        this.state.advanceBlocksAndPauses(game(10), at(TimeOfDay.AT_10_00), null, null, false);
        ForegroundActionProposal.Planned nextBlockItem = this.state.nextProposal(game(10), at(TimeOfDay.AT_10_00), null, null, true);

        // Assert
        assertNotNull(nextBlockItem);
        assertEquals(ExecutionOrigin.PLANNED_BLOCK_ACTION, nextBlockItem.origin());
    }

    // ---- gates ----

    @Test
    void holdsThePick_whileASituationalRunIsInstalled_andDelaysItByTheBreakAfterwards() {
        // Arrange
        this.installRepeating(null, QUICK);
        ForegroundActionProposal.Planned held = this.propose(0);
        this.state.advanceBlocksAndPauses(game(10), day(10), ExecutionOrigin.SITUATIONAL, null, false);
        ForegroundActionProposal.Planned whileSituationalRuns = this.state.nextProposal(game(10), day(10),
                ExecutionOrigin.SITUATIONAL, null, true);
        EndedForegroundRun situationalEnded = new EndedForegroundRun(ExecutionOrigin.SITUATIONAL, game(10), game(60));

        // Act
        ForegroundActionProposal.Planned duringBreak = this.propose(60 + BREAK_TICKS - 1, situationalEnded);
        ForegroundActionProposal.Planned afterBreak = this.propose(60 + BREAK_TICKS, situationalEnded);

        // Assert
        assertNull(whileSituationalRuns);
        assertNull(duringBreak);
        assertSame(held, afterBreak);
        assertFalse(this.state.isBlockActionDue(day(60 + BREAK_TICKS), true));
    }

    @Test
    void offersNothing_whileTheActivityExcludesPlannedWork() {
        // Arrange
        this.installRepeating(null, QUICK);

        // Act
        this.state.advanceBlocksAndPauses(game(0), day(0), null, null, true);
        ForegroundActionProposal.Planned excluded = this.state.nextProposal(game(0), day(0), null, null, false);
        ForegroundActionProposal.Planned admitted = this.propose(1);

        // Assert
        assertNull(excluded);
        assertNotNull(admitted);
    }

    @Test
    void doesNotEvaluateFiller_whileAFailedActionStartPausesSelection() {
        // Arrange
        this.install(block(new AgendaGapFilling.RepeatSequenceFilling(List.of(QUICK)), GIFT));
        ForegroundActionProposal.Planned authored = this.propose(0);
        authored.occurrence().reportAttemptEnded(endedOutcome(authored, ExecutionEndingReason.PRECONDITIONS_FAILED), game(10));

        // Act
        ForegroundActionProposal.Planned duringPause = this.propose(10 + BREAK_TICKS - 1);
        ForegroundActionProposal.Planned afterPause = this.propose(10 + BREAK_TICKS);

        // Assert
        assertNull(duringPause);
        assertNotNull(afterPause);
        assertEquals(ExecutionOrigin.PLANNED_GAP_FILLING, afterPause.origin());
    }

    // ---- installation serial ----

    @Test
    void proposesFillerWithTheInstallationSerial_andTheNextInstallationsSerialAfterReinstalling() {
        // Arrange
        this.installRepeating(null, MEDIUM);
        ForegroundActionProposal.Planned first = this.propose(0);
        InstalledAgenda firstInstalled = this.state.getInstalledAgenda();
        assertNotNull(firstInstalled);

        // Act
        this.installRepeating(null, MEDIUM);
        ForegroundActionProposal.Planned second = this.propose(0);

        // Assert
        InstalledAgenda secondInstalled = this.state.getInstalledAgenda();
        assertNotNull(first);
        assertNotNull(second);
        assertNotNull(secondInstalled);
        assertEquals(firstInstalled.getInstallationSerial(), first.installationSerial());
        assertEquals(secondInstalled.getInstallationSerial(), second.installationSerial());
        assertNotEquals(first.installationSerial(), second.installationSerial());
    }

    // ---- helpers ----

    /**
     * Returns the first game-time offset at which filler resumes after an entry fails to start at offset 10, scanning
     * from the minimum break onward.
     */
    private long resumeGameOffsetAfterFailedStart(ScriptedRandom scriptedRandom) {
        AgendaExecutionState scanned = new AgendaExecutionState(scriptedRandom);
        PlanningBundle scannedBundle = bundleOf(block(new AgendaGapFilling.RepeatSequenceFilling(List.of(QUICK, MEDIUM))));
        scanned.install(scannedBundle, catalog(), AgendaTestBundles.rhythmOf(scannedBundle), BREAK, START_GAME_TIME, BLOCK_START);
        scanned.advanceBlocksAndPauses(game(0), BLOCK_START, null, null, false);
        ForegroundActionProposal.Planned failing = scanned.nextProposal(game(0), BLOCK_START, null, null, true);
        failing.occurrence().reportAttemptEnded(endedOutcome(failing, ExecutionEndingReason.PRECONDITIONS_FAILED), game(10));
        for (long offset = 10 + BREAK_TICKS; offset <= FAR_GAME_TICKS; offset++) {
            scanned.advanceBlocksAndPauses(game(offset), BLOCK_START, null, null, false);
            if (scanned.nextProposal(game(offset), BLOCK_START, null, null, true) != null) {
                return offset;
            }
        }

        throw new AssertionError("Filler never resumed");
    }

    /**
     * Installs a block that repeats QUICK and is followed by a block anchored before bedtime.
     *
     * @return the first block's length in ticks
     */
    private long installQuickFillerBlockEndingAtTenOClock() {
        AgendaBlock first = block(new AgendaGapFilling.RepeatSequenceFilling(List.of(QUICK)));
        AgendaBlock second = blockAt(TimeOfDay.AT_10_00).build();
        this.install(first, second);
        return at(TimeOfDay.AT_10_00) - BLOCK_START;
    }

    private void installRepeating(@Nullable BehaviorInvocation action, AgendaInvocation... repeated) {
        this.install(blockAt(TimeOfDay.AT_08_00)
                .action(action)
                .gapFilling(new AgendaGapFilling.RepeatSequenceFilling(List.of(repeated)))
                .build());
    }

    private void installWeighted(List<AgendaGapFilling.WeightedFillingChoice> choices) {
        this.install(block(new AgendaGapFilling.WeightedRandomFilling(choices)));
    }

    private void install(AgendaBlock... blocks) {
        PlanningBundle bundle = bundleOf(blocks);
        this.state.install(bundle, catalog(), AgendaTestBundles.rhythmOf(bundle), BREAK, START_GAME_TIME, BLOCK_START);
    }

    /**
     * Proposes with the civil clock and simulation clock both at the given offsets from their install moments.
     */
    @Nullable
    private ForegroundActionProposal.Planned propose(long offset) {
        return this.propose(offset, offset, null);
    }

    @Nullable
    private ForegroundActionProposal.Planned propose(long offset, @Nullable EndedForegroundRun lastEnded) {
        return this.propose(offset, offset, lastEnded);
    }

    /**
     * Proposes with the civil clock and simulation clock at separate offsets, so a test can hold the civil clock
     * still while simulation time passes.
     */
    @Nullable
    private ForegroundActionProposal.Planned propose(long gameOffset, long dayOffset) {
        return this.propose(gameOffset, dayOffset, null);
    }

    @Nullable
    private ForegroundActionProposal.Planned propose(long gameOffset, long dayOffset, @Nullable EndedForegroundRun lastEnded) {
        this.state.advanceBlocksAndPauses(game(gameOffset), day(dayOffset), null, lastEnded, false);
        return this.state.nextProposal(game(gameOffset), day(dayOffset), null, lastEnded, true);
    }

    private static EndedForegroundRun complete(ForegroundActionProposal.Planned proposal, long startOffset, long endOffset) {
        proposal.occurrence().reportAttemptStarted(game(startOffset), STARTED_AT);
        proposal.occurrence().reportAttemptEnded(endedOutcome(proposal, ExecutionEndingReason.COMPLETED), game(endOffset));
        return new EndedForegroundRun(proposal.origin(), game(startOffset), game(endOffset));
    }

    private static ExecutionOutcome endedOutcome(ForegroundActionProposal.Planned proposal, ExecutionEndingReason reason) {
        CivilDateTime startedAt = reason.impliesActionStarted() ? new CivilDateTime(0) : null;
        EndedAction endedAction = proposal.endedActionAt(reason, startedAt, new CivilDateTime(1), null);
        assertNotNull(endedAction);
        return endedAction.outcome();
    }

    private static FixedDurationBehaviorCatalog catalog() {
        return new FixedDurationBehaviorCatalog()
                .describing(BehaviorKey.FISHING, QUICK_ESTIMATE)
                .describing(BehaviorKey.PET_ANIMAL, MEDIUM_ESTIMATE)
                .describing(BehaviorKey.EAT_FOOD, SLOW_ESTIMATE)
                .describing(BehaviorKey.BLAST_ORE, (int) BLOCK_LENGTH + 1_000);
    }

    private static long day(long offset) {
        return BLOCK_START + offset;
    }

    private static long game(long offset) {
        return START_GAME_TIME + offset;
    }

    private static BehaviorInvocation behavior(BehaviorKey key) {
        return new BehaviorInvocation(key, "", InvocationArguments.NONE);
    }

    private static AgendaGapFilling.WeightedFillingChoice choice(int weight, AgendaInvocation invocation) {
        return new AgendaGapFilling.WeightedFillingChoice(weight, invocation);
    }

    private static AgendaBlock block(AgendaGapFilling gapFilling) {
        return blockAt(TimeOfDay.AT_08_00).gapFilling(gapFilling).build();
    }

    private static AgendaBlock block(AgendaGapFilling gapFilling, BehaviorInvocation action) {
        return blockAt(TimeOfDay.AT_08_00).action(action).gapFilling(gapFilling).build();
    }

}
