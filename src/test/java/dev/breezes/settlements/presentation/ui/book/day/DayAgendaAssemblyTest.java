package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBlockStanding;
import dev.breezes.settlements.application.ui.book.day.VillagerDayDeed;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFiller;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIntendedBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowIdle;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowRun;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordEntry;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayReplanning;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.presentation.ui.pages.PageRuleGlyph;
import dev.breezes.settlements.presentation.ui.pages.PageStatusMark;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayAgendaAssemblyTest {

    private static final int RECORD_EPOCH = 1;
    private static final int PLAN_SERIAL = 3;

    private static final DayAgendaRowKey UP = DayAgendaRowKey.Fixed.UP;
    private static final DayAgendaRowKey BED = DayAgendaRowKey.Fixed.BED;
    private static final DayAgendaRowKey COVERAGE = DayAgendaRowKey.Fixed.COVERAGE;
    private static final DayAgendaRowKey DROPPED = DayAgendaRowKey.Fixed.DROPPED_ENTRIES;
    private static final DayAgendaRowKey NOTHING_PLANNED = DayAgendaRowKey.Fixed.NOTHING_PLANNED;
    private static final DayAgendaRowKey NO_PLAN = DayAgendaRowKey.Fixed.NO_PLAN;
    private static final DayAgendaRowKey RUNNING_RUN = DayAgendaRowKey.Fixed.RUNNING_RUN;

    // region ordering

    @Test
    void order_rowsBeforeWakeStandAboveUpAndRowsAtOrAfterBedtimeBelowBed() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(ruleBlock(5_000, BackgroundActivity.WORK), actionBlock(7_000, 0, ""),
                        ruleBlock(18_000, BackgroundActivity.REST), ruleBlock(19_000, null)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert
        assertEquals(List.of(block(0), UP, block(1), BED, block(2), block(3)), keys(agenda));
    }

    @Test
    void order_twoTimesInOneDisplayedMinuteTieEvenWhenTheirTicksDiffer() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .wake(at(6_010))
                .bedtime(at(18_010))
                .blocks(List.of(ruleBlock(6_005, BackgroundActivity.WORK), ruleBlock(18_005, BackgroundActivity.REST)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert: Up and Bed lead blocks with earlier anchors in the same displayed minute
        assertEquals(List.of(UP, block(0), BED, block(1)), keys(agenda));
    }

    @Test
    void order_aRunInBedtimesMinuteButBeforeItsTickStandsBelowBed() {
        // Arrange
        VillagerDayPlan plan = planBuilder().bedtime(at(18_010)).build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(deed(18_005, 18_008).build()))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED, entry(0)), keys(agenda));
    }

    @Test
    void order_aMinuteBeforeBedtimeStandsAboveBed() {
        // Arrange
        VillagerDayPlan plan = planBuilder().bedtime(at(18_010)).build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(deed(17_990, 17_995).build()))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, entry(0), BED), keys(agenda));
    }

    @Test
    void order_atOneMinuteTiersRunUpAndBedThenNotesAndReplanThenPlanRowsThenRuns() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .wake(at(7_000))
                .blocks(List.of(actionBlock(7_000, 0, "")))
                .build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .coverageStartedAt(at(7_000))
                .droppedEarlierEntries(true)
                .firstSequence(2)
                .entries(List.of(replanning(7_000), deed(7_000, 7_500).build()))
                .build();
        VillagerDayProgressSnapshot progress = progress(standing(AgendaBlockPosition.AHEAD, AgendaActionStanding.UPCOMING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, record);

        // Assert
        assertEquals(List.of(UP, COVERAGE, DROPPED, entry(2), block(0), entry(3), BED), keys(agenda));
    }

    @Test
    void order_recordEntriesKeepAppendOrderAndOtherwiseSortByTheirOwnTime() {
        // Arrange: the third deed was recorded after a clock rewind, so it ran at an earlier time, and the second
        // started at an earlier tick than the first within the same displayed minute
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(
                        deed(9_010, 9_100).build(),
                        deed(9_000, 9_200).build(),
                        deed(8_000, 8_100).build()))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, entry(2), entry(0), entry(1), BED), keys(agenda));
    }

    @Test
    void order_theRunningRunStandsAfterRecordedRunsOfItsMinute() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(deed(9_010, 9_100).build()))
                .build();
        // The live run started at an earlier tick than the recorded run, within the same displayed minute
        VillagerDayProgressSnapshot progress = progress(runningNow(9_005, ExecutionOrigin.SITUATIONAL, "", null));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress, record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, entry(0), RUNNING_RUN, BED), keys(agenda));
    }

    // endregion

    // region drops

    @Test
    void drops_aBlockActionSkippedAtInstallationHasNoRow() {
        // Arrange: block 0 ended at 08:00, before the installation
        VillagerDayPlan plan = planBuilder()
                .installedAt(at(8_100))
                .blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(8_000, 1, "")))
                .build();
        VillagerDayProgressSnapshot progress = progress(
                standing(AgendaBlockPosition.RESOLVED, AgendaActionStanding.SKIPPED_AT_INSTALLATION),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        assertEquals(List.of(UP, block(1), BED), keys(agenda));
    }

    @Test
    void drops_aBlockWithoutActionWhoseStretchEndedAtOrBeforeInstallationHasNoRuleButTheLastBlockStaysBeforeBedtime() {
        // Arrange: block 0's stretch ends exactly at the installation, block 1's after it, block 2 is last
        VillagerDayPlan plan = planBuilder()
                .installedAt(at(8_000))
                .blocks(List.of(ruleBlock(7_000, BackgroundActivity.WORK), ruleBlock(8_000, BackgroundActivity.MEET),
                        ruleBlock(9_000, BackgroundActivity.IDLE)))
                .build();
        VillagerDayProgressSnapshot progress = progress(noActionStanding(AgendaBlockPosition.RESOLVED),
                noActionStanding(AgendaBlockPosition.CURRENT), noActionStanding(AgendaBlockPosition.AHEAD));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        assertEquals(List.of(UP, block(1), block(2), BED), keys(agenda));
    }

    @Test
    void drops_theLastBlocksRuleIsDroppedWhenInstalledAtOrAfterBedtimeAndKeptBefore() {
        // Arrange: bedtime is 18:00
        // Act
        DayAgenda before = DayAgendaAssembly.forToday(
                todayPlan(planBuilder().blocks(List.of(ruleBlock(9_000, BackgroundActivity.IDLE))).installedAt(at(17_999)).build()), null, null);
        DayAgenda atBedtime = DayAgendaAssembly.forToday(
                todayPlan(planBuilder().blocks(List.of(ruleBlock(9_000, BackgroundActivity.IDLE))).installedAt(at(18_000)).build()), null, null);
        DayAgenda after = DayAgendaAssembly.forToday(
                todayPlan(planBuilder().blocks(List.of(ruleBlock(9_000, BackgroundActivity.IDLE))).installedAt(at(19_000)).build()), null, null);

        // Assert
        assertEquals(List.of(UP, block(0), BED), keys(before));
        assertEquals(List.of(UP, BED), keys(atBedtime));
        assertEquals(List.of(UP, BED), keys(after));
    }

    @Test
    void drops_aRuleWhoseNextAnchorFallsAfterBedtimeIsDroppedOnceBedtimePassed() {
        // Arrange: the stretch of block 0 ends at bedtime, not at block 1's later anchor
        VillagerDayPlan plan = planBuilder()
                .installedAt(at(18_500))
                .blocks(List.of(ruleBlock(9_000, BackgroundActivity.IDLE), ruleBlock(20_000, BackgroundActivity.REST)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert
        assertEquals(List.of(UP, BED), keys(agenda));
    }

    @Test
    void drops_withoutProgressASkippedActionCannotBeKnownSoItsRowShows() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .installedAt(at(17_000))
                .blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(8_000, 1, "")))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert
        assertEquals(List.of(UP, block(0), block(1), BED), keys(agenda));
    }

    @Test
    void drops_withoutProgressARuleWhoseStretchEndedBeforeInstallationIsStillDropped() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .installedAt(at(8_000))
                .blocks(List.of(ruleBlock(7_000, BackgroundActivity.WORK), ruleBlock(8_000, BackgroundActivity.MEET)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert
        assertEquals(List.of(UP, block(1), BED), keys(agenda));
    }

    @Test
    void drops_tomorrowDropsNothing() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .installedAt(null)
                .blocks(List.of(ruleBlock(7_000, BackgroundActivity.WORK), actionBlock(8_000, 0, "")))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forTomorrow(plan);

        // Assert
        assertEquals(List.of(UP, block(0), block(1), BED), keys(agenda));
    }

    // endregion

    // region plan rows and rules

    @Test
    void blockRule_namesItsIntentionWithItsGlyphAndSpareTimeWithTheFlower() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(ruleBlock(7_000, BackgroundActivity.WORK), ruleBlock(8_000, BackgroundActivity.MEET),
                        ruleBlock(9_000, BackgroundActivity.IDLE), ruleBlock(10_000, BackgroundActivity.REST),
                        ruleBlock(11_000, null)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert
        List<PageRuleGlyph> glyphs = new ArrayList<>();
        List<BackgroundActivity> intentions = new ArrayList<>();
        for (int block = 0; block < 5; block++) {
            DayAgendaRow.Rule rule = assertInstanceOf(DayAgendaRow.Rule.class, agenda.rows().get(1 + block));
            assertEquals(DayAgendaRow.Rule.Kind.BLOCK, rule.kind());
            glyphs.add(rule.glyph());
            intentions.add(rule.intention());
        }
        assertEquals(List.of(PageRuleGlyph.HAMMER, PageRuleGlyph.BELL, PageRuleGlyph.FLOWER, PageRuleGlyph.HOUSE,
                PageRuleGlyph.FLOWER), glyphs);
        assertEquals(Arrays.asList(BackgroundActivity.WORK, BackgroundActivity.MEET, BackgroundActivity.IDLE,
                BackgroundActivity.REST, null), intentions);
    }

    @Test
    void upAndBed_carryTheExactTimesAndTheirGlyphs() {
        // Arrange
        VillagerDayPlan plan = planBuilder().wake(at(6_123)).bedtime(at(21_456)).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert
        DayAgendaRow.Rule up = assertInstanceOf(DayAgendaRow.Rule.class, agenda.rows().get(0));
        DayAgendaRow.Rule bed = assertInstanceOf(DayAgendaRow.Rule.class, agenda.rows().get(2));
        assertEquals(new RuleFacts(DayAgendaRow.Rule.Kind.UP, PageRuleGlyph.SUN, at(6_123)), ruleFacts(up));
        assertEquals(new RuleFacts(DayAgendaRow.Rule.Kind.BED, PageRuleGlyph.MOON, at(21_456)), ruleFacts(bed));
    }

    @Test
    void planRow_timeIsAlwaysTheAnchorAndTheReasonIsCarried() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 1, "Wool is due"))).build();
        VillagerDayProgressSnapshot progress = progress(runningStanding(AgendaBlockPosition.CURRENT, at(7_400)));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        DayAgendaRow.PlanRow row = planRow(agenda, block(0));
        assertEquals(at(7_000), row.plannedFor());
        assertEquals("Wool is due", row.reason());
        assertEquals(plan.behaviors().get(1).display(), row.display());
    }

    @ParameterizedTest
    @EnumSource(value = AgendaActionStanding.class,
            names = {"UPCOMING", "WAITING", "RUNNING", "OUTSIDE_WAKING_HOURS", "AGENDA_BEHIND_THE_CLOCK"})
    void planRow_unendedStandingsClaimTheirOwnMarkAndWords(AgendaActionStanding actionStanding) {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        AgendaBlockPosition position = actionStanding == AgendaActionStanding.WAITING
                ? AgendaBlockPosition.CURRENT : AgendaBlockPosition.AHEAD;
        VillagerDayBlockStanding standing = actionStanding == AgendaActionStanding.RUNNING
                ? runningStanding(AgendaBlockPosition.CURRENT, at(7_300))
                : standing(position, actionStanding);

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress(standing), null);

        // Assert
        DayAgendaRow.PlanRow row = planRow(agenda, block(0));
        switch (actionStanding) {
            case UPCOMING ->
                    assertClaims(row, PageStatusMark.UPCOMING, new DayAgendaPlanRowStatusWords.ComingUp(), false);
            case WAITING -> assertClaims(row, PageStatusMark.WAITING, new DayAgendaPlanRowStatusWords.Waiting(), false);
            case RUNNING -> assertClaims(row, PageStatusMark.UNDERWAY,
                    new DayAgendaRunningSince(at(7_300)), false);
            case OUTSIDE_WAKING_HOURS -> assertClaims(row, PageStatusMark.DID_NOT_HAPPEN,
                    new DayAgendaPlanRowStatusWords.PlanRowEnding(VillagerDayOutcome.OFF_HOURS, null), true);
            case AGENDA_BEHIND_THE_CLOCK -> assertClaims(row, null, null, false);
            default -> throw new AssertionError(actionStanding);
        }
    }

    @ParameterizedTest
    @EnumSource(VillagerDayOutcome.class)
    void planRow_endedActionClaimsItsOutcomeAndSettles(VillagerDayOutcome outcome) {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayBlockStanding ended = VillagerDayFixtures.endedStanding(outcome);

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress(ended), null);

        // Assert
        PageStatusMark expectedMark = switch (outcome) {
            case FINISHED -> PageStatusMark.FINISHED;
            case CUT_SHORT, INTERRUPTED, STOPPED -> PageStatusMark.STOPPED_EARLY;
            case NO_TIME, OFF_HOURS, SKIPPED, COULD_NOT -> PageStatusMark.DID_NOT_HAPPEN;
        };
        CivilDateTime expectedTime = outcome == VillagerDayOutcome.FINISHED ? ended.actionEndedAt() : null;
        assertClaims(planRow(agenda, block(0)), expectedMark,
                new DayAgendaPlanRowStatusWords.PlanRowEnding(outcome, expectedTime), true);
    }

    @Test
    void planRow_anActionOverrunningItsResolvedBlockStaysUnsettledWhileItRuns() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayProgressSnapshot progress = progress(runningStanding(AgendaBlockPosition.RESOLVED, at(7_100)));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        assertFalse(planRow(agenda, block(0)).settled());
    }

    @Test
    void planRow_anEndedActionSettlesEvenWhileItsBlockIsStillCurrent() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayBlockStanding endedOnCurrentBlock = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.CURRENT)
                .actionStanding(AgendaActionStanding.ENDED)
                .actionStartedAt(at(7_000))
                .outcome(VillagerDayOutcome.FINISHED)
                .actionEndedAt(at(7_200))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress(endedOnCurrentBlock), null);

        // Assert
        assertTrue(planRow(agenda, block(0)).settled());
    }

    @Test
    void planRow_withoutProgressClaimsNothingAndIsNotSettled() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, "Why not"))).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, null);

        // Assert
        DayAgendaRow.PlanRow row = planRow(agenda, block(0));
        assertClaims(row, null, null, false);
        assertEquals("Why not", row.reason());
    }

    @Test
    void tomorrow_everyPlanRowIsUpcomingAndUnsettled() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .installedAt(null)
                .blocks(List.of(actionBlock(7_000, 0, ""), ruleBlock(8_000, BackgroundActivity.WORK),
                        actionBlock(9_000, 1, ""), actionBlock(19_000, 0, "")))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forTomorrow(plan);

        // Assert
        assertClaims(planRow(agenda, block(0)), PageStatusMark.UPCOMING, new DayAgendaPlanRowStatusWords.ComingUp(), false);
        assertClaims(planRow(agenda, block(2)), PageStatusMark.UPCOMING, new DayAgendaPlanRowStatusWords.ComingUp(), false);
        // Block 3 is anchored after bedtime, so no waking hour holds it, yet tomorrow claims only that it is coming up
        assertClaims(planRow(agenda, block(3)), PageStatusMark.UPCOMING, new DayAgendaPlanRowStatusWords.ComingUp(), false);
        assertEquals(0, agenda.initialFirstRow());
    }

    // endregion

    // region record rows

    @Test
    void record_withAPlanItsRowsWaitForProgress() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .coverageStartedAt(at(8_000))
                .entries(List.of(deed(9_000, 9_100).build()))
                .build();

        // Act
        DayAgenda withoutProgress = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), null, record);
        DayAgenda withProgress = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED), keys(withoutProgress));
        assertEquals(List.of(UP, NOTHING_PLANNED, COVERAGE, entry(0), BED), keys(withProgress));
    }

    @Test
    void record_withProgressButNoRecordShowsNoRunsAndNoRunningRun() {
        // Arrange
        VillagerDayProgressSnapshot progress = progress(runningNow(9_000, ExecutionOrigin.SITUATIONAL, "", null));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress, null);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED), keys(agenda));
    }

    @Test
    void record_aBlocksOwnDeedFoldsIntoItsRowAndEveryOtherDeedIsARunRow() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(
                        deed(7_000, 7_500).origin(ExecutionOrigin.PLANNED_BLOCK_ACTION).belongsToTodaysPlan(true).build(),
                        deed(8_000, 8_100).origin(ExecutionOrigin.PLANNED_BLOCK_ACTION).belongsToTodaysPlan(false)
                                .reason("Old plan").build(),
                        deed(9_000, 9_100).build()))
                .build();
        VillagerDayProgressSnapshot progress = progress(VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, record);

        // Assert
        assertEquals(List.of(UP, block(0), entry(1), entry(2), BED), keys(agenda));
    }

    @Test
    void runningRun_ofABlockThatStandsRunningFoldsIntoThatBlocksRow() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayProgressSnapshot progress = progress(
                runningNow(7_100, ExecutionOrigin.PLANNED_BLOCK_ACTION, "Wool is due", null),
                runningStanding(AgendaBlockPosition.CURRENT, at(7_100)));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, recordBuilder().build());

        // Assert
        assertEquals(List.of(UP, block(0), BED), keys(agenda));
    }

    @Test
    void runningRun_ofAResolvedBlockThatStandsRunningHasNoSeparateRow() {
        // Arrange: the action overruns its block, which has resolved
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayProgressSnapshot progress = progress(
                runningNow(7_100, ExecutionOrigin.PLANNED_BLOCK_ACTION, "", null),
                runningStanding(AgendaBlockPosition.RESOLVED, at(7_100)));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, recordBuilder().build());

        // Assert
        assertEquals(List.of(UP, block(0), BED), keys(agenda));
    }

    @Test
    void runningRun_ofAReplacedPlansPlannedBlockShowsItsReason() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayProgressSnapshot progress = progress(
                runningNow(7_100, ExecutionOrigin.PLANNED_BLOCK_ACTION, "From the old plan", null),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, recordBuilder().build());

        // Assert
        DayAgendaRow.RunRow row = runRow(agenda, RUNNING_RUN);
        assertEquals(new DayAgendaRunSecondText.ReplacedPlanReason("From the old plan"), row.secondText());
        assertEquals(PageStatusMark.UNDERWAY, row.mark());
        assertEquals(new DayAgendaRunningSince(at(7_100)), row.statusWords());
        assertFalse(row.settled());
        assertEquals(at(7_100), row.time());
    }

    @Test
    void runningRun_withoutAnOriginIsAPreparedActionAndHasNoRow() {
        // Arrange
        VillagerDayProgressSnapshot progress = progress(runningNow(9_000, null, "", null));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress, recordBuilder().build());

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED), keys(agenda));
    }

    @Test
    void runningRun_anIdleVillagerHasNoRunningRun() {
        // Arrange
        VillagerDayProgressSnapshot progress = VillagerDayFixtures.progressBuilder()
                .now(new VillagerDayNowIdle(VillagerDayIdleActivity.IDLE, null))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress, recordBuilder().build());

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED), keys(agenda));
    }

    @Test
    void runRow_secondTextSaysHowTheRunCameAboutWithItsRecipientUnlessAReplacedPlansReasonExists() {
        // Arrange
        ActionRecipient recipient = VillagerDayFixtures.recipient();
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(
                        deed(7_000, 7_100).origin(ExecutionOrigin.PLANNED_BLOCK_ACTION).reason("Replaced reason").build(),
                        deed(8_000, 8_100).origin(ExecutionOrigin.PLANNED_BLOCK_ACTION).recipient(recipient).build(),
                        deed(9_000, 9_100).origin(ExecutionOrigin.PLANNED_GAP_FILLING).build(),
                        deed(10_000, 10_100).origin(ExecutionOrigin.SITUATIONAL).recipient(recipient).build()))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(new DayAgendaRunSecondText.ReplacedPlanReason("Replaced reason"),
                runRow(agenda, entry(0)).secondText());
        assertEquals(new DayAgendaRunSecondText.HowItCameAbout(ExecutionOrigin.PLANNED_BLOCK_ACTION, recipient),
                runRow(agenda, entry(1)).secondText());
        assertEquals(new DayAgendaRunSecondText.HowItCameAbout(ExecutionOrigin.PLANNED_GAP_FILLING, null),
                runRow(agenda, entry(2)).secondText());
        assertEquals(new DayAgendaRunSecondText.HowItCameAbout(ExecutionOrigin.SITUATIONAL, recipient),
                runRow(agenda, entry(3)).secondText());
    }

    @Test
    void runRow_aChanceRunNeverShowsAReason() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(deed(9_000, 9_100).origin(ExecutionOrigin.SITUATIONAL).build()))
                .build();
        VillagerDayProgressSnapshot progress = progress(
                runningNow(10_000, ExecutionOrigin.SITUATIONAL, "A chance's own why", null));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress, record);

        // Assert
        assertInstanceOf(DayAgendaRunSecondText.HowItCameAbout.class, runRow(agenda, entry(0)).secondText());
        assertInstanceOf(DayAgendaRunSecondText.HowItCameAbout.class, runRow(agenda, RUNNING_RUN).secondText());
    }

    @ParameterizedTest
    @EnumSource(VillagerDayOutcome.class)
    void runRow_endedRunClaimsItsOutcomeWithItsTimeAndSettles(VillagerDayOutcome outcome) {
        // Arrange
        VillagerDayDeed deed = outcome.impliesActionStarted()
                ? deed(7_000, 7_500).outcome(outcome).build()
                : deed(7_000, 7_500).origin(ExecutionOrigin.PLANNED_BLOCK_ACTION).outcome(outcome)
                .startedAt(null).build();
        VillagerDayRecordSnapshot record = recordBuilder().entries(List.of(deed)).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        DayAgendaRow.RunRow row = runRow(agenda, entry(0));
        PageStatusMark expectedMark = switch (outcome) {
            case FINISHED -> PageStatusMark.FINISHED;
            case CUT_SHORT, INTERRUPTED, STOPPED -> PageStatusMark.STOPPED_EARLY;
            case NO_TIME, OFF_HOURS, SKIPPED, COULD_NOT -> PageStatusMark.DID_NOT_HAPPEN;
        };
        assertEquals(expectedMark, row.mark());
        assertEquals(new DayAgendaRunRowStatusWords.RunRowEnding(outcome,
                outcome == VillagerDayOutcome.OFF_HOURS ? null : at(7_500)), row.statusWords());
        assertTrue(row.settled());
        assertEquals(outcome.impliesActionStarted() ? at(7_000) : at(7_500), row.time());
    }

    @Test
    void runRow_namesTheRecordsBehaviorNotThePlans() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .behaviors(List.of(VillagerDayFixtures.behavior("zero"), VillagerDayFixtures.behavior("one")))
                .entries(List.of(deed(9_000, 9_100).behaviorIndex(1).build()))
                .build();
        VillagerDayPlan plan = planBuilder().behaviors(List.of(VillagerDayFixtures.behavior("plan_only"))).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress(), record);

        // Assert
        assertEquals(record.behaviors().get(1).display(), runRow(agenda, entry(0)).display());
    }

    @Test
    void runRow_aRunThatStartedBeforeTheDayStandsAtItsEndAndShowsIt() {
        // Arrange: the run crosses midnight, so the displayed time must come from its ending
        VillagerDayDeed carriedOver = deed(0, 0)
                .startedAt(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY - 1, 23_800))
                .endedAt(at(300))
                .build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(deed(9_000, 9_100).build(), carriedOver, deed(100, 150).build()))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert: it stands after the 00:06 run, at its 00:18 end, not above it at yesterday's start
        assertEquals(List.of(entry(2), entry(1), UP, NOTHING_PLANNED, entry(0), BED), keys(agenda));
        assertEquals(at(300), runRow(agenda, entry(1)).time());
    }

    @Test
    void runRow_aRunStillRunningFromYesterdayStandsFirstAmongTheDaysFirstMinuteRunsAndShowsItsStart() {
        // Arrange
        CivilDateTime startedYesterday = VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY - 1, 23_800);
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(deed(0, 8).build(), deed(100, 150).build()))
                .build();
        VillagerDayProgressSnapshot progress = VillagerDayFixtures.progressBuilder()
                .now(VillagerDayNowRun.builder()
                        .display(VillagerDayFixtures.behavior("fishing").display())
                        .startedAt(startedYesterday)
                        .origin(ExecutionOrigin.SITUATIONAL)
                        .recipient(null)
                        .reason("")
                        .build())
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress, record);

        // Assert
        assertEquals(List.of(RUNNING_RUN, entry(0), entry(1), UP, NOTHING_PLANNED, BED), keys(agenda));
        DayAgendaRow.RunRow running = runRow(agenda, RUNNING_RUN);
        assertEquals(startedYesterday, running.time());
        assertEquals(new DayAgendaRunningSince(startedYesterday), running.statusWords());
    }

    @Test
    void runRow_aRunThatStartedOnTheNextCalendarDayAfterARewindSortsByItsOwnStart() {
        // Arrange: the clock was rewound after the run started tomorrow, so it ended on the record's day
        VillagerDayDeed startedTomorrow = deed(0, 0)
                .startedAt(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY + 1, 1_000))
                .endedAt(at(9_000))
                .build();
        VillagerDayRecordSnapshot record = recordBuilder().entries(List.of(startedTomorrow)).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED, entry(0)), keys(agenda));
        assertEquals(startedTomorrow.startedAt(), runRow(agenda, entry(0)).time());
    }

    @Test
    void runRow_aRunStartedTheSameDayShowsItsStart() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder().entries(List.of(deed(9_000, 9_100).build())).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(at(9_000), runRow(agenda, entry(0)).time());
    }

    @Test
    void coverageNote_standsAtWhenRecordingBegan() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder().coverageStartedAt(at(8_000)).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, COVERAGE, BED), keys(agenda));
        DayAgendaRow.Note note = assertInstanceOf(DayAgendaRow.Note.class, row(agenda, COVERAGE));
        assertEquals(DayAgendaRow.Note.Kind.RECORDING_BEGAN, note.kind());
        assertEquals(at(8_000), note.time());
    }

    // endregion

    // region replan rules

    @Test
    void replanRule_isDrawnOnlyAfterADeedRecordedSinceThePreviousReplanning() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(
                        replanning(7_000),
                        deed(7_100, 7_200).build(),
                        replanning(8_000),
                        replanning(8_500),
                        deed(9_000, 9_100).build(),
                        replanning(9_500)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, entry(1), entry(2), entry(4), entry(5), BED), keys(agenda));
        DayAgendaRow.Rule rule = assertInstanceOf(DayAgendaRow.Rule.class, row(agenda, entry(2)));
        assertEquals(new RuleFacts(DayAgendaRow.Rule.Kind.NEW_PLAN, PageRuleGlyph.QUILL, at(8_000)), ruleFacts(rule));
    }

    @Test
    void replanRule_aBlocksOwnDeedStillCountsAsADeedBetweenReplannings() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(
                        deed(7_000, 7_500).origin(ExecutionOrigin.PLANNED_BLOCK_ACTION).belongsToTodaysPlan(true).build(),
                        replanning(8_000)))
                .build();
        VillagerDayProgressSnapshot progress = progress(VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, record);

        // Assert
        assertEquals(List.of(UP, block(0), entry(1), BED), keys(agenda));
    }

    @Test
    void replanRule_entriesDroppedBeforeTheFirstKeptReplanningCountAsADeed() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .droppedEarlierEntries(true)
                .firstSequence(5)
                .entries(List.of(replanning(8_000)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, DROPPED, entry(5), BED), keys(agenda));
    }

    @Test
    void replanRule_isNeverDrawnWithoutAPlan() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .planSerial(0)
                .entries(List.of(deed(7_000, 7_100).build(), replanning(8_000)))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(noPlanToday(), null, record);

        // Assert
        assertEquals(List.of(NO_PLAN, entry(0)), keys(agenda));
    }

    // endregion

    // region dropped note

    @Test
    void droppedNote_standsJustBeforeTheOldestKeptEntryEvenWhenThatEntryHasNoRowOfItsOwn() {
        // Arrange: the oldest kept entry shares a minute with a plan row and has no row of its own
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(8_000, 1, ""))).build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .droppedEarlierEntries(true)
                .firstSequence(4)
                .entries(List.of(
                        deed(8_000, 8_500).origin(ExecutionOrigin.PLANNED_BLOCK_ACTION).belongsToTodaysPlan(true).build(),
                        deed(9_000, 9_100).build()))
                .build();
        VillagerDayProgressSnapshot progress = progress(
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, record);

        // Assert
        assertEquals(List.of(UP, block(0), DROPPED, block(1), entry(5), BED), keys(agenda));
    }

    @Test
    void droppedNote_followsTheOldestKeptEntrysTimeNotTheTopOfTheList() {
        // Arrange: the oldest kept entry ran at 09:00 and a later-recorded one at 08:00 after a rewind
        VillagerDayRecordSnapshot record = recordBuilder()
                .droppedEarlierEntries(true)
                .firstSequence(1)
                .entries(List.of(deed(9_000, 9_100).build(), deed(8_000, 8_100).build()))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, entry(2), DROPPED, entry(1), BED), keys(agenda));
    }

    @Test
    void droppedNote_isAbsentWhenNothingWasDropped() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder().entries(List.of(deed(9_000, 9_100).build())).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertFalse(keys(agenda).contains(DROPPED));
    }

    // endregion

    // region keys

    @Test
    void keys_aRestartedRecordNeverLendsItsKeysToTheOldOnesRows() {
        // Arrange
        List<VillagerDayRecordEntry> entries = List.of(deed(9_000, 9_100).build());
        VillagerDayRecordSnapshot first = recordBuilder().epoch(1).entries(entries).build();
        VillagerDayRecordSnapshot restarted = recordBuilder().epoch(2).entries(entries).build();

        // Act
        DayAgenda before = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), first);
        DayAgenda after = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), restarted);

        // Assert
        assertTrue(keys(before).contains(new DayAgendaRowKey.RecordEntry(1, 0)));
        assertTrue(keys(after).contains(new DayAgendaRowKey.RecordEntry(2, 0)));
        assertFalse(keys(after).contains(new DayAgendaRowKey.RecordEntry(1, 0)));
    }

    @Test
    void keys_anEntryIsNamedByTheFirstSequenceAndItsPosition() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .droppedEarlierEntries(true)
                .firstSequence(7)
                .entries(List.of(deed(9_000, 9_100).build(), deed(9_200, 9_300).build()))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), record);

        // Assert
        assertTrue(keys(agenda).containsAll(List.of(entry(7), entry(8))));
    }

    @Test
    void keys_anAgendaWithEveryKindOfRowHasDistinctKeys() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(actionBlock(7_000, 0, ""), ruleBlock(8_000, BackgroundActivity.WORK)))
                .build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .coverageStartedAt(at(6_500))
                .droppedEarlierEntries(true)
                .firstSequence(1)
                .entries(List.of(deed(7_000, 7_100).build(), replanning(7_500)))
                .build();
        VillagerDayProgressSnapshot progress = progress(runningNow(9_000, ExecutionOrigin.SITUATIONAL, "", null),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING), noActionStanding(AgendaBlockPosition.AHEAD));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, record);

        // Assert
        assertEquals(List.of(UP, COVERAGE, DROPPED, block(0), entry(1), entry(2), block(1), RUNNING_RUN, BED),
                keys(agenda));
    }

    // endregion

    // region states

    @Test
    void noPlan_showsTheNoteThenRecordRowsInTimeOrderWithNoFrameOrReplanRules() {
        // Arrange
        VillagerDayRecordSnapshot record = recordBuilder()
                .planSerial(0)
                .coverageStartedAt(at(9_000))
                .entries(List.of(deed(11_000, 11_100).build(), replanning(10_000), deed(10_000, 10_100).build()))
                .build();
        VillagerDayProgressSnapshot progress = VillagerDayFixtures.progressBuilder()
                .planSerial(0)
                .now(runningNow(12_000, ExecutionOrigin.SITUATIONAL, "", null).now())
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(noPlanToday(), progress, record);

        // Assert
        assertEquals(List.of(NO_PLAN, COVERAGE, entry(2), entry(0), RUNNING_RUN), keys(agenda));
        assertEquals(4, agenda.initialFirstRow());
    }

    @Test
    void noPlan_withoutARecordIsTheNoteAlone() {
        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(noPlanToday(), null, null);

        // Assert
        assertEquals(List.of(NO_PLAN), keys(agenda));
        assertEquals(0, agenda.initialFirstRow());
    }

    @Test
    void noPlan_aRunFromACarriedOverDayStillUsesTheRecordsDayAsTheAgendasDay() {
        // Arrange
        VillagerDayDeed carriedOver = deed(0, 0)
                .startedAt(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY - 1, 23_800))
                .endedAt(at(300))
                .build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .planSerial(0)
                .entries(List.of(deed(9_000, 9_100).build(), carriedOver))
                .build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(noPlanToday(), null, record);

        // Assert
        assertEquals(List.of(NO_PLAN, entry(1), entry(0)), keys(agenda));
        assertEquals(at(300), runRow(agenda, entry(1)).time());
    }

    @Test
    void emptyPlan_putsNothingPlannedDirectlyUnderUpEvenBesideAMinuteSharingNote() {
        // Arrange
        VillagerDayPlan plan = planBuilder().wake(at(7_000)).build();
        VillagerDayRecordSnapshot record = recordBuilder().coverageStartedAt(at(7_000)).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress(), record);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, COVERAGE, BED), keys(agenda));
        assertEquals(DayAgendaRow.Note.Kind.NOTHING_PLANNED,
                assertInstanceOf(DayAgendaRow.Note.class, row(agenda, NOTHING_PLANNED)).kind());
    }

    @Test
    void tomorrow_showsUpBedAndRulesWithNothingRecorded() {
        // Arrange
        VillagerDayPlan emptyPlan = planBuilder().installedAt(null).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forTomorrow(emptyPlan);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED), keys(agenda));
        assertEquals(0, agenda.initialFirstRow());
    }

    // endregion

    // region initial first row

    @Test
    void initialFirstRow_isTheRowJustAboveTheCurrentBlocksRow() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(actionBlock(7_000, 0, ""), ruleBlock(8_000, BackgroundActivity.WORK),
                        actionBlock(9_000, 1, ""), actionBlock(10_000, 0, "")))
                .build();
        VillagerDayProgressSnapshot progress = progress(
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                noActionStanding(AgendaBlockPosition.RESOLVED),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING),
                standing(AgendaBlockPosition.AHEAD, AgendaActionStanding.UPCOMING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        assertEquals(List.of(UP, block(0), block(1), block(2), block(3), BED), keys(agenda));
        assertEquals(2, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_aCurrentBlocksRuleCountsAsItsRow() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(actionBlock(7_000, 0, ""), ruleBlock(8_000, BackgroundActivity.WORK)))
                .build();
        VillagerDayProgressSnapshot progress = progress(
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                noActionStanding(AgendaBlockPosition.CURRENT));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        assertEquals(1, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_isClampedAtTheTopWhenTheCurrentRowIsFirst() {
        // Arrange: the current block's row stands above Up, as the first row
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(5_000, 0, ""))).build();
        VillagerDayProgressSnapshot progress = progress(standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        assertEquals(List.of(block(0), UP, BED), keys(agenda));
        assertEquals(0, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_aRunningRunIsACurrentRowWhenNoBlockIsCurrent() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(15_000, 0, "")))
                .build();
        VillagerDayRecordSnapshot record = recordBuilder().build();
        VillagerDayProgressSnapshot progress = progress(runningNow(10_000, ExecutionOrigin.SITUATIONAL, "", null),
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                standing(AgendaBlockPosition.AHEAD, AgendaActionStanding.UPCOMING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, record);

        // Assert
        assertEquals(List.of(UP, block(0), RUNNING_RUN, block(1), BED), keys(agenda));
        assertEquals(1, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_theEarlierOfTheCurrentBlockAndTheRunningRunWins() {
        // Arrange: the chance started before the block's anchor so the running row precedes the current block
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(10_000, 0, "")))
                .build();
        VillagerDayProgressSnapshot progress = progress(runningNow(8_000, ExecutionOrigin.SITUATIONAL, "", null),
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, recordBuilder().build());

        // Assert
        assertEquals(List.of(UP, block(0), RUNNING_RUN, block(1), BED), keys(agenda));
        assertEquals(1, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_aCurrentBlockAfterSkippedBlocksIsPlacedJustAboveItsRowNotAtTheTop() {
        // Arrange: blocks 0 and 1 ended before the installation and were skipped, runs fill the stretch
        VillagerDayPlan plan = planBuilder()
                .installedAt(at(8_100))
                .blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(7_500, 1, ""), actionBlock(8_000, 0, ""),
                        actionBlock(9_000, 1, "")))
                .build();
        VillagerDayRecordSnapshot record = recordBuilder()
                .entries(List.of(deed(7_100, 7_200).build(), deed(7_600, 7_700).build()))
                .build();
        VillagerDayProgressSnapshot progress = progress(
                standing(AgendaBlockPosition.RESOLVED, AgendaActionStanding.SKIPPED_AT_INSTALLATION),
                standing(AgendaBlockPosition.RESOLVED, AgendaActionStanding.SKIPPED_AT_INSTALLATION),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING),
                standing(AgendaBlockPosition.AHEAD, AgendaActionStanding.UPCOMING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, record);

        // Assert
        assertEquals(List.of(UP, entry(0), entry(1), block(2), block(3), BED), keys(agenda));
        assertEquals(2, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_aCurrentBlockStandingBeforeTheRunningRunWinsOverIt() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(8_000, 0, "")))
                .build();
        VillagerDayProgressSnapshot progress = progress(runningNow(10_000, ExecutionOrigin.SITUATIONAL, "", null),
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                standing(AgendaBlockPosition.CURRENT, AgendaActionStanding.WAITING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, recordBuilder().build());

        // Assert
        assertEquals(List.of(UP, block(0), block(1), RUNNING_RUN, BED), keys(agenda));
        assertEquals(1, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_withNothingCurrentIsTheTopWhileABlockIsAheadAndTheEndOnceEveryBlockResolved() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(8_000, 0, ""))).build();
        VillagerDayProgressSnapshot ahead = progress(
                standing(AgendaBlockPosition.AHEAD, AgendaActionStanding.UPCOMING),
                standing(AgendaBlockPosition.AHEAD, AgendaActionStanding.UPCOMING));
        VillagerDayProgressSnapshot resolved = progress(
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.STOPPED));

        // Act
        DayAgenda aheadAgenda = DayAgendaAssembly.forToday(todayPlan(plan), ahead, null);
        DayAgenda resolvedAgenda = DayAgendaAssembly.forToday(todayPlan(plan), resolved, null);

        // Assert
        assertEquals(0, aheadAgenda.initialFirstRow());
        assertEquals(resolvedAgenda.rows().size() - 1, resolvedAgenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_aPlanWithNoBlocksCountsAsResolved() {
        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(planBuilder().build()), progress(), null);

        // Assert
        assertEquals(List.of(UP, NOTHING_PLANNED, BED), keys(agenda));
        assertEquals(2, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_isTheTopWhileProgressIsPending() {
        // Arrange
        VillagerDayPlan plan = planBuilder().blocks(List.of(actionBlock(7_000, 0, ""))).build();

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), null, recordBuilder().build());

        // Assert
        assertEquals(0, agenda.initialFirstRow());
    }

    @Test
    void initialFirstRow_aBlockRunningPastItsResolvedBlockIsTheRunningRow() {
        // Arrange
        VillagerDayPlan plan = planBuilder()
                .blocks(List.of(actionBlock(7_000, 0, ""), actionBlock(8_000, 0, ""), actionBlock(9_000, 0, "")))
                .build();
        VillagerDayProgressSnapshot progress = progress(
                VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED),
                runningStanding(AgendaBlockPosition.RESOLVED, at(8_100)),
                standing(AgendaBlockPosition.AHEAD, AgendaActionStanding.UPCOMING));

        // Act
        DayAgenda agenda = DayAgendaAssembly.forToday(todayPlan(plan), progress, null);

        // Assert
        assertEquals(List.of(UP, block(0), block(1), block(2), BED), keys(agenda));
        assertEquals(1, agenda.initialFirstRow());
    }

    // endregion

    // region helpers

    private record RuleFacts(DayAgendaRow.Rule.Kind kind, PageRuleGlyph glyph, CivilDateTime time) {

    }

    private static RuleFacts ruleFacts(DayAgendaRow.Rule rule) {
        return new RuleFacts(rule.kind(), rule.glyph(), rule.time());
    }

    private static CivilDateTime at(int civilTick) {
        return VillagerDayFixtures.at(civilTick);
    }

    private static DayAgendaRowKey block(int index) {
        return new DayAgendaRowKey.Block(index);
    }

    private static DayAgendaRowKey entry(int sequence) {
        return new DayAgendaRowKey.RecordEntry(RECORD_EPOCH, sequence);
    }

    private static List<DayAgendaRowKey> keys(DayAgenda agenda) {
        return agenda.rows().stream().map(DayAgendaRow::key).toList();
    }

    private static DayAgendaRow row(DayAgenda agenda, DayAgendaRowKey key) {
        return agenda.rows().stream()
                .filter(candidate -> candidate.key().equals(key))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No row with key " + key + " in " + keys(agenda)));
    }

    private static DayAgendaRow.PlanRow planRow(DayAgenda agenda, DayAgendaRowKey key) {
        return assertInstanceOf(DayAgendaRow.PlanRow.class, row(agenda, key));
    }

    private static DayAgendaRow.RunRow runRow(DayAgenda agenda, DayAgendaRowKey key) {
        return assertInstanceOf(DayAgendaRow.RunRow.class, row(agenda, key));
    }

    private static void assertClaims(DayAgendaRow.PlanRow row,
                                     @Nullable PageStatusMark mark,
                                     @Nullable DayAgendaPlanRowStatusWords words,
                                     boolean settled) {
        assertEquals(mark, row.mark());
        assertEquals(words, row.statusWords());
        assertEquals(settled, row.settled());
    }

    /**
     * Builder for a plan on the fixture day, with installation at 01:00 by default.
     */
    private static VillagerDayPlan.VillagerDayPlanBuilder planBuilder() {
        return VillagerDayFixtures.planBuilder()
                .wake(at(6_000))
                .bedtime(at(18_000))
                .installedAt(at(1_000))
                .behaviors(VillagerDayFixtures.distinctBehaviors(2));
    }

    private static VillagerDayPlanSnapshot todayPlan(VillagerDayPlan plan) {
        return VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY)
                .planSerial(PLAN_SERIAL)
                .plan(plan)
                .build();
    }

    private static VillagerDayPlanSnapshot noPlanToday() {
        return VillagerDayPlanSnapshot.builder().day(VillagerDayPlanDay.TODAY).planSerial(0).plan(null).build();
    }

    private static VillagerDayPlanBlock actionBlock(int anchorTick, int behaviorIndex, String reason) {
        return VillagerDayPlanBlock.builder()
                .anchor(at(anchorTick))
                .action(VillagerDayIntendedBehavior.builder().behaviorIndex(behaviorIndex).reason(reason).build())
                .filler(VillagerDayFiller.ambientOnly())
                .intention(null)
                .build();
    }

    private static VillagerDayPlanBlock ruleBlock(int anchorTick, @Nullable BackgroundActivity intention) {
        return VillagerDayPlanBlock.builder()
                .anchor(at(anchorTick))
                .action(null)
                .filler(VillagerDayFiller.ambientOnly())
                .intention(intention)
                .build();
    }

    private static VillagerDayBlockStanding standing(AgendaBlockPosition position, AgendaActionStanding actionStanding) {
        return VillagerDayBlockStanding.builder().position(position).actionStanding(actionStanding).build();
    }

    private static VillagerDayBlockStanding noActionStanding(AgendaBlockPosition position) {
        return VillagerDayBlockStanding.builder().position(position).build();
    }

    private static VillagerDayBlockStanding runningStanding(AgendaBlockPosition position, CivilDateTime startedAt) {
        return VillagerDayBlockStanding.builder()
                .position(position)
                .actionStanding(AgendaActionStanding.RUNNING)
                .actionStartedAt(startedAt)
                .build();
    }

    private static VillagerDayProgressSnapshot progress(VillagerDayBlockStanding... standings) {
        return VillagerDayFixtures.progressBuilder().standings(List.of(standings)).build();
    }

    /**
     * Progress for the given running action and block standings.
     */
    private static VillagerDayProgressSnapshot progress(RunningNow runningNow, VillagerDayBlockStanding... standings) {
        return VillagerDayFixtures.progressBuilder().standings(List.of(standings)).now(runningNow.now()).build();
    }

    private record RunningNow(VillagerDayNowRun now) {

    }

    private static RunningNow runningNow(int startTick,
                                         @Nullable ExecutionOrigin origin,
                                         String reason,
                                         @Nullable ActionRecipient recipient) {
        BehaviorDisplayMetadata display = VillagerDayFixtures.behavior("running_thing").display();
        return new RunningNow(VillagerDayNowRun.builder()
                .display(display)
                .startedAt(at(startTick))
                .origin(origin)
                .recipient(recipient)
                .reason(reason)
                .build());
    }

    private static VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder recordBuilder() {
        return VillagerDayFixtures.recordBuilder()
                .epoch(RECORD_EPOCH)
                .behaviors(VillagerDayFixtures.distinctBehaviors(2));
    }

    private static VillagerDayDeed.VillagerDayDeedBuilder deed(int startTick, int endTick) {
        return VillagerDayFixtures.deedBuilder().startedAt(at(startTick)).endedAt(at(endTick));
    }

    private static VillagerDayRecordEntry replanning(int adoptedTick) {
        return new VillagerDayReplanning(at(adoptedTick));
    }

    // endregion

}
