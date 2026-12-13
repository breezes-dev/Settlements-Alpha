package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBlockStanding;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFiller;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFillerEntry;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIntendedBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNoChanceReason;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNow;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowIdle;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowRun;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DayNowAssemblyTest {

    private static final int PLAN_SERIAL = 3;

    private static final BehaviorDisplayMetadata SHEAR_SHEEP = VillagerDayFixtures.behavior("shear_sheep").display();
    private static final BehaviorDisplayMetadata FISHING = VillagerDayFixtures.behavior("fishing").display();
    private static final BehaviorDisplayMetadata WALK_DOG = VillagerDayFixtures.behavior("walk_dog").display();

    private static final CivilDateTime FIRST_ANCHOR = VillagerDayFixtures.at(7_000);
    private static final CivilDateTime SECOND_ANCHOR = VillagerDayFixtures.at(9_000);
    private static final CivilDateTime THIRD_ANCHOR = VillagerDayFixtures.at(11_000);
    private static final CivilDateTime STARTED_AT = VillagerDayFixtures.at(7_500);
    private static final CivilDateTime SINCE = VillagerDayFixtures.at(8_000);

    // region states

    @Test
    void states_loading_saysNothingBeyondTheHeading() {
        // Act
        DayNow now = DayNowAssembly.forToday(null, null);

        // Assert
        assertEquals(new DayNow(null, null, "", null, null), now);
    }

    @Test
    void states_noPlanForToday_keepsTheHeaderTheProgressCarriesAndSaysNothingInParticular() {
        // Arrange
        VillagerDayProgressSnapshot progress = progressOf(0, List.of(), List.of(), null, runNow("", null, null));

        // Act
        DayNow now = DayNowAssembly.forToday(noPlanSnapshot(), progress);

        // Assert
        assertEquals(new DayNow.Action.Running(SHEAR_SHEEP), now.header().action());
        assertEquals(note(DayNow.ChanceSection.Note.Kind.NOTHING_IN_PARTICULAR), now.chances());
        assertNull(now.spareTime());
    }

    @Test
    void states_noPlanForTodayAndNoProgress_hasNoHeaderButStillSaysNothingInParticular() {
        // Act
        DayNow now = DayNowAssembly.forToday(noPlanSnapshot(), null);

        // Assert
        assertNull(now.header());
        assertEquals(note(DayNow.ChanceSection.Note.Kind.NOTHING_IN_PARTICULAR), now.chances());
    }

    @Test
    void states_planHeldWithProgressPending_claimsNothingBeyondThePlan() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR)), List.of(chance(0, "a")));

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), null);

        // Assert
        assertNull(now.header());
        assertNull(now.spareTime());
        assertEquals("", now.reason());
        assertEquals(new DayNow.ChanceSection.Pending(), now.chances());
    }

    @Test
    void states_planHeldWithProgressPendingAndNoChances_saysNothingInParticularFromThePlanAlone() {
        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(planWith(List.of(), List.of())), null);

        // Assert
        assertEquals(new DayNow.ChanceSection.Note(DayNow.ChanceSection.Note.Kind.NOTHING_IN_PARTICULAR),
                now.chances());
    }

    @Test
    void states_progressForAnotherPlanSerial_isRejected() {
        // Arrange
        VillagerDayProgressSnapshot progress = progressOf(PLAN_SERIAL + 1, List.of(), List.of(), null, null);

        // Act & Assert
        assertThrows(IllegalArgumentException.class,
                () -> DayNowAssembly.forToday(snapshotOf(planWith(List.of(), List.of())), progress));
    }

    // endregion

    // region status line

    @ParameterizedTest
    @EnumSource(ExecutionOrigin.class)
    void status_aRun_isSinceItsStartWhateverItsOrigin(ExecutionOrigin origin) {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(actionBlock(FIRST_ANCHOR)), List.of());
        VillagerDayProgressSnapshot progress = progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.CURRENT, true)), List.of(), null,
                runNow("", origin, null));

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progress);

        // Assert
        assertEquals(new DayNow.StatusLine.Since(STARTED_AT), now.header().status());
    }

    @ParameterizedTest
    @EnumSource(value = VillagerDayIdleActivity.class, names = {"WORK", "MEET", "IDLE", "REST"})
    void status_idleInABlockWithAnAction_isBetweenTasks(VillagerDayIdleActivity activity) {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(actionBlock(FIRST_ANCHOR), spareBlock(SECOND_ANCHOR)), List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.CURRENT, true), standing(AgendaBlockPosition.AHEAD, false)),
                List.of(), null, idleNow(activity, SINCE)));

        // Assert
        assertEquals(new DayNow.StatusLine.BetweenTasks(), now.header().status());
    }

    @ParameterizedTest
    @EnumSource(value = VillagerDayIdleActivity.class, names = {"WORK", "MEET", "IDLE", "REST"})
    void status_idleInABlockWithNoAction_isUntilTheNextBlocksAnchor(VillagerDayIdleActivity activity) {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR), actionBlock(SECOND_ANCHOR)), List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.CURRENT, false), standing(AgendaBlockPosition.AHEAD, true)),
                List.of(), null, idleNow(activity, SINCE)));

        // Assert
        assertEquals(new DayNow.StatusLine.Until(SECOND_ANCHOR), now.header().status());
    }

    @Test
    void status_idleInTheLastBlockWithNoAction_isUntilBedtime() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(actionBlock(FIRST_ANCHOR), spareBlock(SECOND_ANCHOR)), List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.RESOLVED, true), standing(AgendaBlockPosition.CURRENT, false)),
                List.of(), null, idleNow(VillagerDayIdleActivity.IDLE, SINCE)));

        // Assert
        assertEquals(new DayNow.StatusLine.Until(plan.bedtime()), now.header().status());
    }

    @Test
    void status_idleBeforeAnyBlockIsCurrent_isUntilTheFirstBlockAhead() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(actionBlock(FIRST_ANCHOR), actionBlock(SECOND_ANCHOR)), List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.AHEAD, true), standing(AgendaBlockPosition.AHEAD, true)),
                List.of(), null, idleNow(VillagerDayIdleActivity.WORK, SINCE)));

        // Assert
        assertEquals(new DayNow.StatusLine.Until(FIRST_ANCHOR), now.header().status());
    }

    @Test
    void status_idleWithNoBlockCurrentAndNoneAhead_isSinceWhenItBegan() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(actionBlock(FIRST_ANCHOR)), List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.RESOLVED, true)), List.of(), null,
                idleNow(VillagerDayIdleActivity.MEET, SINCE)));

        // Assert
        assertEquals(new DayNow.StatusLine.Since(SINCE), now.header().status());
    }

    @Test
    void status_idleWithNoBlockCurrentNoneAheadAndUnknownStart_isUnknown() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(actionBlock(FIRST_ANCHOR)), List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.RESOLVED, true)), List.of(), null,
                idleNow(VillagerDayIdleActivity.MEET, null)));

        // Assert
        assertEquals(new DayNow.StatusLine.Unknown(), now.header().status());
    }

    @ParameterizedTest
    @EnumSource(value = VillagerDayIdleActivity.class, names = {"WORK", "MEET", "IDLE", "REST"}, mode =
            EnumSource.Mode.EXCLUDE)
    void status_idleInAnyOtherActivity_isSinceWhenItBeganEvenInABlockWithNoAction(
            VillagerDayIdleActivity activity) {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR), actionBlock(SECOND_ANCHOR)), List.of());
        List<VillagerDayBlockStanding> standings = List.of(standing(AgendaBlockPosition.CURRENT, false),
                standing(AgendaBlockPosition.AHEAD, true));

        // Act
        DayNow known = DayNowAssembly.forToday(snapshotOf(plan),
                progressOf(PLAN_SERIAL, standings, List.of(), null, idleNow(activity, SINCE)));
        DayNow unknown = DayNowAssembly.forToday(snapshotOf(plan),
                progressOf(PLAN_SERIAL, standings, List.of(), null, idleNow(activity, null)));

        // Assert
        assertEquals(new DayNow.StatusLine.Since(SINCE), known.header().status());
        assertEquals(new DayNow.StatusLine.Unknown(), unknown.header().status());
    }

    @Test
    void status_idleWithNoPlanForToday_isSinceWhenItBegan() {
        // Act
        DayNow now = DayNowAssembly.forToday(noPlanSnapshot(),
                progressOf(0, List.of(), List.of(), null, idleNow(VillagerDayIdleActivity.WORK, SINCE)));

        // Assert
        assertEquals(new DayNow.Action.Idle(VillagerDayIdleActivity.WORK), now.header().action());
        assertEquals(new DayNow.StatusLine.Since(SINCE), now.header().status());
    }

    // endregion

    // region reason and recipient

    @ParameterizedTest
    @EnumSource(value = ExecutionOrigin.class, names = {"PLANNED_BLOCK_ACTION", "SITUATIONAL"})
    void reason_aRunsOwnReason_isDrawnForEveryOriginButSpareTime(ExecutionOrigin origin) {
        // Act
        DayNow now = DayNowAssembly.forToday(noPlanSnapshot(),
                progressOf(0, List.of(), List.of(), null, runNow("The wool is ready", origin, null)));

        // Assert
        assertEquals("The wool is ready", now.reason());
    }

    @Test
    void reason_aSpareTimePicksReason_staysOff() {
        // Act
        DayNow now = DayNowAssembly.forToday(noPlanSnapshot(), progressOf(0, List.of(), List.of(), null,
                runNow("A nice quiet pick", ExecutionOrigin.PLANNED_GAP_FILLING, null)));

        // Assert
        assertEquals("", now.reason());
    }

    @Test
    void reason_aRunWithNoReasonOrAnIdleState_hasNone() {
        // Act
        DayNow preparedRun = DayNowAssembly.forToday(noPlanSnapshot(),
                progressOf(0, List.of(), List.of(), null, runNow("", null, null)));
        DayNow idle = DayNowAssembly.forToday(noPlanSnapshot(),
                progressOf(0, List.of(), List.of(), null, idleNow(VillagerDayIdleActivity.WORK, SINCE)));

        // Assert
        assertEquals("", preparedRun.reason());
        assertEquals("", idle.reason());
    }

    @Test
    void recipient_aRunWithOne_carriesIt() {
        // Arrange
        ActionRecipient recipient = VillagerDayFixtures.recipient();

        // Act
        DayNow now = DayNowAssembly.forToday(noPlanSnapshot(),
                progressOf(0, List.of(), List.of(), null, runNow("", ExecutionOrigin.SITUATIONAL, recipient)));

        // Assert
        assertEquals(recipient, now.recipient());
    }

    @Test
    void recipient_aRunWithNoneOrAnIdleState_hasNone() {
        // Act
        DayNow run = DayNowAssembly.forToday(noPlanSnapshot(),
                progressOf(0, List.of(), List.of(), null, runNow("", ExecutionOrigin.SITUATIONAL, null)));
        DayNow idle = DayNowAssembly.forToday(noPlanSnapshot(),
                progressOf(0, List.of(), List.of(), null, idleNow(VillagerDayIdleActivity.IDLE, SINCE)));

        // Assert
        assertNull(run.recipient());
        assertNull(idle.recipient());
    }

    // endregion

    // region spare time

    @Test
    void spareTime_inTheCurrentBlockWithNoAction_showsEachDistinctBehaviorInFillerOrder() {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.REPEAT_SEQUENCE, behaviorEntry(1), breakEntry(),
                behaviorEntry(0), behaviorEntry(1));
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, filler, null)), List.of());

        // Act
        DayNow.SpareTime spareTime = DayNowAssembly.forToday(snapshotOf(plan), currentBlockProgress(1)).spareTime();

        // Assert
        assertEquals(List.of(FISHING, SHEAR_SHEEP), spareTime.behaviorsToShow());
    }

    @Test
    void spareTime_weighted_namesEachDistinctChoiceOnce() {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.WEIGHTED_RANDOM, behaviorEntry(1), breakEntry(),
                behaviorEntry(1), breakEntry(), behaviorEntry(0));
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, filler, BackgroundActivity.WORK)),
                List.of());

        // Act
        DayNow.SpareTime spareTime = DayNowAssembly.forToday(snapshotOf(plan), currentBlockProgress(1)).spareTime();

        // Assert
        assertEquals(AgendaGapFillingMode.WEIGHTED_RANDOM, spareTime.mode());
        assertEquals(List.of(new DayNow.Choice.OfBehavior(FISHING), new DayNow.Choice.OfBreak(false),
                new DayNow.Choice.OfBehavior(SHEAR_SHEEP)), spareTime.choices());
    }

    @Test
    void spareTime_repeated_namesEveryEntryInOrder() {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.REPEAT_SEQUENCE, behaviorEntry(1), breakEntry(),
                behaviorEntry(1));
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, filler, null)), List.of());

        // Act
        DayNow.SpareTime spareTime = DayNowAssembly.forToday(snapshotOf(plan), currentBlockProgress(1)).spareTime();

        // Assert
        assertEquals(AgendaGapFillingMode.REPEAT_SEQUENCE, spareTime.mode());
        assertEquals(List.of(new DayNow.Choice.OfBehavior(FISHING), new DayNow.Choice.OfBreak(false),
                new DayNow.Choice.OfBehavior(FISHING)), spareTime.choices());
    }

    @ParameterizedTest
    @EnumSource(BackgroundActivity.class)
    void spareTime_aBreakIsRestfulExactlyInABlockWhoseIntentionIsRest(BackgroundActivity intention) {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.WEIGHTED_RANDOM, behaviorEntry(0), breakEntry());
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, filler, intention)), List.of());

        // Act
        DayNow.SpareTime spareTime = DayNowAssembly.forToday(snapshotOf(plan), currentBlockProgress(1)).spareTime();

        // Assert
        assertEquals(new DayNow.Choice.OfBreak(intention == BackgroundActivity.REST), spareTime.choices().get(1));
    }

    @Test
    void spareTime_ofBreaksAlone_hasNoStrip() {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.REPEAT_SEQUENCE, breakEntry(), breakEntry());
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, filler, null)), List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), currentBlockProgress(1));

        // Assert
        assertNull(now.spareTime());
    }

    @Test
    void spareTime_ambient_hasNoStrip() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, VillagerDayFiller.ambientOnly(), null)),
                List.of());

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), currentBlockProgress(1));

        // Assert
        assertNull(now.spareTime());
    }

    @Test
    void spareTime_inACurrentBlockThatHasAnAction_hasNoStrip() {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.WEIGHTED_RANDOM, behaviorEntry(1));
        VillagerDayPlan plan = planWith(List.of(blockWith(FIRST_ANCHOR, 0, filler)), List.of());
        VillagerDayProgressSnapshot progress = progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.CURRENT, true)), List.of(), null, null);

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progress);

        // Assert
        assertNull(now.spareTime());
    }

    @Test
    void spareTime_inABlockThatIsNotCurrent_hasNoStrip() {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.WEIGHTED_RANDOM, behaviorEntry(1));
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, filler, null),
                spareBlock(SECOND_ANCHOR, filler, null)), List.of());
        VillagerDayProgressSnapshot progress = progressOf(PLAN_SERIAL,
                List.of(standing(AgendaBlockPosition.RESOLVED, false), standing(AgendaBlockPosition.AHEAD, false)),
                List.of(), null, null);

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progress);

        // Assert
        assertNull(now.spareTime());
    }

    @Test
    void spareTime_isShownWhateverHoldsTheHeader() {
        // Arrange
        VillagerDayFiller filler = filler(AgendaGapFillingMode.WEIGHTED_RANDOM, behaviorEntry(1));
        VillagerDayPlan plan = planWith(List.of(spareBlock(FIRST_ANCHOR, filler, null)), List.of());
        List<VillagerDayBlockStanding> standings = List.of(standing(AgendaBlockPosition.CURRENT, false));

        // Act
        DayNow whileRunning = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL, standings,
                List.of(), null, runNow("", ExecutionOrigin.PLANNED_GAP_FILLING, null)));
        DayNow whileIdle = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL, standings,
                List.of(), null, idleNow(VillagerDayIdleActivity.COMBAT, SINCE)));
        DayNow whileUnknown = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL, standings,
                List.of(), null, null));

        // Assert
        assertEquals(List.of(FISHING), whileRunning.spareTime().behaviorsToShow());
        assertEquals(List.of(FISHING), whileIdle.spareTime().behaviorsToShow());
        assertEquals(List.of(FISHING), whileUnknown.spareTime().behaviorsToShow());
    }

    // endregion

    // region chances

    @Test
    void chances_theOpenOnesAreRowsInPlanOrderWithTheirOwnReasons() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(), List.of(chance(1, "one"), chance(0, "two"), chance(2, "three")));

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan),
                progressOf(PLAN_SERIAL, List.of(), List.of(true, false, true), null, null));

        // Assert
        assertEquals(new DayNow.ChanceSection.Open(List.of(new DayNow.OpenChance(0, FISHING, "one"),
                new DayNow.OpenChance(2, WALK_DOG, "three"))), now.chances());
    }

    @Test
    void chances_twoNamingTheSameBehavior_stayTwoRows() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(), List.of(chance(0, "first"), chance(0, "second")));

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan),
                progressOf(PLAN_SERIAL, List.of(), List.of(true, true), null, null));

        // Assert
        assertEquals(new DayNow.ChanceSection.Open(List.of(new DayNow.OpenChance(0, SHEAR_SHEEP, "first"),
                new DayNow.OpenChance(1, SHEAR_SHEEP, "second"))), now.chances());
    }

    @ParameterizedTest
    @EnumSource(VillagerDayNoChanceReason.class)
    void chances_noneOpen_isOneNoteForTheServersReason(VillagerDayNoChanceReason reason) {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(), List.of(chance(0, "")));

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan),
                progressOf(PLAN_SERIAL, List.of(), List.of(false), reason, null));

        // Assert
        DayNow.ChanceSection.Note.Kind expected = switch (reason) {
            case ASLEEP -> DayNow.ChanceSection.Note.Kind.CLOSED_ASLEEP;
            case REST -> DayNow.ChanceSection.Note.Kind.CLOSED_REST;
            case NOT_NOW -> DayNow.ChanceSection.Note.Kind.CLOSED_NOT_NOW;
        };
        assertEquals(note(expected), now.chances());
    }

    @Test
    void chances_aPlanWithNone_saysNothingInParticular() {
        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(planWith(List.of(), List.of())),
                progressOf(PLAN_SERIAL, List.of(), List.of(), null, null));

        // Assert
        assertEquals(note(DayNow.ChanceSection.Note.Kind.NOTHING_IN_PARTICULAR), now.chances());
    }

    @Test
    void chances_aChanceRunningNowStaysInTheList() {
        // Arrange
        VillagerDayPlan plan = planWith(List.of(), List.of(chance(1, "")));

        // Act
        DayNow now = DayNowAssembly.forToday(snapshotOf(plan), progressOf(PLAN_SERIAL, List.of(), List.of(true), null,
                runNow("", ExecutionOrigin.SITUATIONAL, null)));

        // Assert
        assertInstanceOf(DayNow.ChanceSection.Open.class, now.chances());
    }

    // endregion

    private static DayNow.ChanceSection note(DayNow.ChanceSection.Note.Kind kind) {
        return new DayNow.ChanceSection.Note(kind);
    }

    /**
     * Progress with block 0 current and no action standing, for plans whose only block has spare time.
     */
    private static VillagerDayProgressSnapshot currentBlockProgress(int blockCount) {
        VillagerDayBlockStanding[] standings = new VillagerDayBlockStanding[blockCount];
        Arrays.fill(standings, standing(AgendaBlockPosition.CURRENT, false));
        return progressOf(PLAN_SERIAL, List.of(standings), List.of(), null, null);
    }

    private static VillagerDayPlanSnapshot noPlanSnapshot() {
        return VillagerDayPlanSnapshot.builder().day(VillagerDayPlanDay.TODAY).planSerial(0).plan(null).build();
    }

    private static VillagerDayPlanSnapshot snapshotOf(VillagerDayPlan plan) {
        return VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(PLAN_SERIAL)
                .plan(plan)
                .build();
    }

    /**
     * A plan whose behavior table is shear sheep, fishing, and walk dog, at indices 0, 1, and 2.
     */
    private static VillagerDayPlan planWith(List<VillagerDayPlanBlock> blocks,
                                            List<VillagerDayIntendedBehavior> chances) {
        return VillagerDayFixtures.planBuilder()
                .blocks(blocks)
                .chances(chances)
                .behaviors(List.of(VillagerDayFixtures.behavior("shear_sheep"),
                        VillagerDayFixtures.behavior("fishing"), VillagerDayFixtures.behavior("walk_dog")))
                .build();
    }

    private static VillagerDayIntendedBehavior chance(int behaviorIndex, String reason) {
        return VillagerDayIntendedBehavior.builder().behaviorIndex(behaviorIndex).reason(reason).build();
    }

    private static VillagerDayPlanBlock actionBlock(CivilDateTime anchor) {
        return blockWith(anchor, 0, VillagerDayFiller.ambientOnly());
    }

    private static VillagerDayPlanBlock blockWith(CivilDateTime anchor, int actionBehaviorIndex,
                                                  VillagerDayFiller filler) {
        return VillagerDayPlanBlock.builder()
                .anchor(anchor)
                .action(chance(actionBehaviorIndex, ""))
                .filler(filler)
                .build();
    }

    private static VillagerDayPlanBlock spareBlock(CivilDateTime anchor) {
        return spareBlock(anchor, VillagerDayFiller.ambientOnly(), null);
    }

    private static VillagerDayPlanBlock spareBlock(CivilDateTime anchor, VillagerDayFiller filler,
                                                   @Nullable BackgroundActivity intention) {
        return VillagerDayPlanBlock.builder()
                .anchor(anchor)
                .action(null)
                .filler(filler)
                .intention(intention)
                .build();
    }

    private static VillagerDayFiller filler(AgendaGapFillingMode mode, VillagerDayFillerEntry... entries) {
        return new VillagerDayFiller(mode, List.of(entries));
    }

    private static VillagerDayFillerEntry behaviorEntry(int behaviorIndex) {
        return VillagerDayFillerEntry.ofBehavior(behaviorIndex);
    }

    private static VillagerDayFillerEntry breakEntry() {
        return VillagerDayFillerEntry.ofBreak();
    }

    /**
     * A block's standing with a waiting, upcoming, or finished action when it has one.
     */
    private static VillagerDayBlockStanding standing(AgendaBlockPosition position, boolean hasAction) {
        if (!hasAction) {
            return VillagerDayBlockStanding.builder().position(position).build();
        }
        return switch (position) {
            case AHEAD -> VillagerDayBlockStanding.builder()
                    .position(position)
                    .actionStanding(AgendaActionStanding.UPCOMING)
                    .build();
            case CURRENT -> VillagerDayBlockStanding.builder()
                    .position(position)
                    .actionStanding(AgendaActionStanding.WAITING)
                    .build();
            case RESOLVED -> VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED);
        };
    }

    private static VillagerDayProgressSnapshot progressOf(int planSerial,
                                                          List<VillagerDayBlockStanding> standings,
                                                          List<Boolean> openChances,
                                                          @Nullable VillagerDayNoChanceReason noChanceReason,
                                                          @Nullable VillagerDayNow now) {
        return VillagerDayProgressSnapshot.builder()
                .planSerial(planSerial)
                .standings(standings)
                .now(now)
                .openChances(openChances)
                .noChanceReason(noChanceReason)
                .build();
    }

    private static VillagerDayNow runNow(String reason, @Nullable ExecutionOrigin origin,
                                         @Nullable ActionRecipient recipient) {
        return VillagerDayNowRun.builder()
                .display(SHEAR_SHEEP)
                .startedAt(STARTED_AT)
                .origin(origin)
                .recipient(recipient)
                .reason(reason)
                .build();
    }

    private static VillagerDayNow idleNow(VillagerDayIdleActivity activity, @Nullable CivilDateTime since) {
        return VillagerDayNowIdle.builder().activity(activity).since(since).build();
    }

}
