package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBlockStanding;
import dev.breezes.settlements.application.ui.book.day.VillagerDayDeed;
import dev.breezes.settlements.application.ui.book.day.VillagerDayNowRun;
import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordEntry;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayReplanning;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.time.CivilTime;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.presentation.ui.pages.PageRuleGlyph;
import dev.breezes.settlements.presentation.ui.pages.PageStatusMark;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Assembles the Day agenda from plan, progress, and record snapshots. The rows and initial scroll position depend
 * only on snapshot data.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DayAgendaAssembly {

    private static final int MINUTES_PER_DAY = 24 * 60;

    /**
     * Assembles today's agenda. With a plan, marks require progress, and record content and standalone runs require
     * both progress and the record. With an absent plan, the record can contribute rows while progress is pending.
     *
     * @param todayPlan the snapshot for today, including when it contains no plan
     * @param progress  progress with today's plan serial and one standing per block, or null while pending
     * @param record    the day record with today's plan serial, or null while pending
     */
    public static DayAgenda forToday(VillagerDayPlanSnapshot todayPlan,
                                     @Nullable VillagerDayProgressSnapshot progress,
                                     @Nullable VillagerDayRecordSnapshot record) {
        VillagerDayPlan plan = todayPlan.plan();
        if (plan == null) {
            return withoutPlan(progress, record);
        }

        Placements placements = new Placements();
        addWakeAndBedtime(plan, placements);
        addBlockRows(plan, progress, false, placements);
        if (record != null && progress != null) {
            addRecordRows(plan, record, progress, plan.calendarDay(), placements);
        }
        List<DayAgendaRow> rows = placements.sortedRows();
        addNothingPlannedUnderWake(plan, rows);
        return new DayAgenda(rows, progress == null ? 0 : initialFirstRowWithProgress(rows, progress));
    }

    /**
     * Assembles a static agenda from the staged plan alone. Every block is shown, and every plan row is upcoming.
     *
     * @param plan the staged plan, with no installation time
     */
    public static DayAgenda forTomorrow(VillagerDayPlan plan) {
        Placements placements = new Placements();
        addWakeAndBedtime(plan, placements);
        addBlockRows(plan, null, true, placements);
        List<DayAgendaRow> rows = placements.sortedRows();
        addNothingPlannedUnderWake(plan, rows);
        return new DayAgenda(rows, 0);
    }

    private static DayAgenda withoutPlan(@Nullable VillagerDayProgressSnapshot progress,
                                         @Nullable VillagerDayRecordSnapshot record) {
        List<DayAgendaRow> rows = new ArrayList<>();
        rows.add(DayAgendaRow.Note.builder()
                .key(DayAgendaRowKey.Fixed.NO_PLAN)
                .kind(DayAgendaRow.Note.Kind.NO_PLAN_FOR_TODAY)
                .build());
        if (record != null) {
            Placements placements = new Placements();
            addRecordRows(null, record, progress, record.calendarDay(), placements);
            rows.addAll(placements.sortedRows());
        }
        return new DayAgenda(rows, rows.size() - 1);
    }

    private static void addWakeAndBedtime(VillagerDayPlan plan, Placements placements) {
        placements.add(DayAgendaRow.Rule.builder()
                .key(DayAgendaRowKey.Fixed.UP)
                .kind(DayAgendaRow.Rule.Kind.UP)
                .glyph(PageRuleGlyph.SUN)
                .time(plan.wake())
                .build(), plan.wake(), Tier.WAKE_AND_BEDTIME, false);
        placements.add(DayAgendaRow.Rule.builder()
                .key(DayAgendaRowKey.Fixed.BED)
                .kind(DayAgendaRow.Rule.Kind.BED)
                .glyph(PageRuleGlyph.MOON)
                .time(plan.bedtime())
                .build(), plan.bedtime(), Tier.WAKE_AND_BEDTIME, false);
    }

    /**
     * Adds the note directly below Up when the plan has no blocks.
     */
    private static void addNothingPlannedUnderWake(VillagerDayPlan plan, List<DayAgendaRow> rows) {
        if (!plan.blocks().isEmpty()) {
            return;
        }
        // Sorting by time and tier could put a row that shares Up's minute between Up and its note
        int wakeIndex = indexOfKey(rows, DayAgendaRowKey.Fixed.UP);
        rows.add(wakeIndex + 1, DayAgendaRow.Note.builder()
                .key(DayAgendaRowKey.Fixed.NOTHING_PLANNED)
                .kind(DayAgendaRow.Note.Kind.NOTHING_PLANNED)
                .build());
    }

    private static void addBlockRows(VillagerDayPlan plan,
                                     @Nullable VillagerDayProgressSnapshot progress,
                                     boolean staticAgenda,
                                     Placements placements) {
        List<VillagerDayPlanBlock> blocks = plan.blocks();
        for (int index = 0; index < blocks.size(); index++) {
            VillagerDayPlanBlock block = blocks.get(index);
            DayAgendaRowKey key = new DayAgendaRowKey.Block(index);
            if (block.action() == null) {
                // A rule can drop before progress arrives because the plan determines the stretch end and install time
                if (stretchEndedByInstallation(plan, index)) {
                    continue;
                }
                placements.add(blockRule(key, block), block.anchor(), Tier.PLAN_ROW, false);
                continue;
            }

            VillagerDayBlockStanding standing = progress == null ? null : progress.standings().get(index);
            if (standing != null
                    && standing.actionStanding() == AgendaActionStanding.SKIPPED_AT_INSTALLATION) {
                continue;
            }
            PlanRowStatus status = planRowStatus(standing, staticAgenda);
            BehaviorDisplayMetadata display = plan.behaviors().get(block.action().behaviorIndex()).display();
            placements.add(DayAgendaRow.PlanRow.builder()
                    .key(key)
                    .display(display)
                    .plannedFor(block.anchor())
                    .mark(status.mark())
                    .statusWords(status.words())
                    .reason(block.action().reason())
                    .settled(status.settled())
                    .build(), block.anchor(), Tier.PLAN_ROW, false);
        }
    }

    /**
     * Returns whether the block's stretch ended at or before installation. Returns false for an uninstalled plan.
     * The stretch ends at the earlier of the next block's anchor and bedtime, or at bedtime for the last block.
     */
    private static boolean stretchEndedByInstallation(VillagerDayPlan plan, int blockIndex) {
        CivilDateTime installedAt = plan.installedAt();
        if (installedAt == null) {
            return false;
        }
        CivilDateTime stretchEnd = plan.bedtime();
        if (blockIndex + 1 < plan.blocks().size()) {
            CivilDateTime nextAnchor = plan.blocks().get(blockIndex + 1).anchor();
            stretchEnd = nextAnchor.isBefore(stretchEnd) ? nextAnchor : stretchEnd;
        }
        return !installedAt.isBefore(stretchEnd);
    }

    private static DayAgendaRow.Rule blockRule(DayAgendaRowKey key, VillagerDayPlanBlock block) {
        BackgroundActivity intention = block.intention();
        return DayAgendaRow.Rule.builder()
                .key(key)
                .kind(DayAgendaRow.Rule.Kind.BLOCK)
                .intention(intention)
                .glyph(intention == null ? PageRuleGlyph.FLOWER : switch (intention) {
                    case WORK -> PageRuleGlyph.HAMMER;
                    case MEET -> PageRuleGlyph.BELL;
                    case IDLE -> PageRuleGlyph.FLOWER;
                    case REST -> PageRuleGlyph.HOUSE;
                })
                .time(block.anchor())
                .build();
    }

    /**
     * The plan row's status for the given action standing. Settlement follows that standing, so an overrunning action
     * stays unsettled while it runs.
     */
    private static PlanRowStatus planRowStatus(@Nullable VillagerDayBlockStanding standing, boolean staticAgenda) {
        if (staticAgenda) {
            return new PlanRowStatus(PageStatusMark.UPCOMING, new DayAgendaPlanRowStatusWords.ComingUp(), false);
        }
        if (standing == null) {
            return new PlanRowStatus(null, null, false);
        }
        return switch (standing.actionStanding()) {
            case UPCOMING ->
                    new PlanRowStatus(PageStatusMark.UPCOMING, new DayAgendaPlanRowStatusWords.ComingUp(), false);
            case WAITING -> new PlanRowStatus(PageStatusMark.WAITING, new DayAgendaPlanRowStatusWords.Waiting(), false);
            case RUNNING -> new PlanRowStatus(PageStatusMark.UNDERWAY,
                    new DayAgendaRunningSince(standing.actionStartedAt()), false);
            case ENDED -> new PlanRowStatus(markForOutcome(standing.outcome()),
                    new DayAgendaPlanRowStatusWords.PlanRowEnding(standing.outcome(),
                            standing.outcome() == VillagerDayOutcome.FINISHED ? standing.actionEndedAt() : null),
                    true);
            case OUTSIDE_WAKING_HOURS -> new PlanRowStatus(PageStatusMark.DID_NOT_HAPPEN,
                    new DayAgendaPlanRowStatusWords.PlanRowEnding(VillagerDayOutcome.OFF_HOURS, null), true);
            // The agenda has not caught up with the clock, so neither coming up, waiting, nor an ending is true
            case AGENDA_BEHIND_THE_CLOCK -> new PlanRowStatus(null, null, false);
            case SKIPPED_AT_INSTALLATION ->
                    throw new IllegalStateException("A skipped action has no plan row to describe");
        };
    }

    private static PageStatusMark markForOutcome(VillagerDayOutcome outcome) {
        if (outcome == VillagerDayOutcome.FINISHED) {
            return PageStatusMark.FINISHED;
        }
        return outcome.impliesActionStarted() ? PageStatusMark.STOPPED_EARLY : PageStatusMark.DID_NOT_HAPPEN;
    }

    private static void addRecordRows(@Nullable VillagerDayPlan plan,
                                      VillagerDayRecordSnapshot record,
                                      @Nullable VillagerDayProgressSnapshot progress,
                                      long agendaDay,
                                      Placements placements) {
        CivilDateTime coverageStartedAt = record.coverageStartedAt();
        if (coverageStartedAt != null) {
            placements.add(DayAgendaRow.Note.builder()
                    .key(DayAgendaRowKey.Fixed.COVERAGE)
                    .kind(DayAgendaRow.Note.Kind.RECORDING_BEGAN)
                    .time(coverageStartedAt)
                    .build(), coverageStartedAt, Tier.COVERAGE_NOTE, false);
        }

        // Dropped entries count as a deed before the first retained replanning
        boolean deedSinceLastReplanning = record.droppedEarlierEntries();
        List<VillagerDayRecordEntry> entries = record.entries();
        for (int position = 0; position < entries.size(); position++) {
            VillagerDayRecordEntry entry = entries.get(position);
            DayAgendaRowKey key = new DayAgendaRowKey.RecordEntry(record.epoch(), record.firstSequence() + position);
            CivilDateTime placedAt = switch (entry) {
                case VillagerDayDeed deed -> deedRowTime(deed, agendaDay);
                case VillagerDayReplanning replanning -> replanning.adoptedAt();
            };
            if (position == 0 && record.droppedEarlierEntries()) {
                placements.add(DayAgendaRow.Note.builder()
                        .key(DayAgendaRowKey.Fixed.DROPPED_ENTRIES)
                        .kind(DayAgendaRow.Note.Kind.EARLIER_ENTRIES_DROPPED)
                        .build(), placedAt, Tier.DROPPED_ENTRIES_NOTE, false);
            }

            switch (entry) {
                case VillagerDayDeed deed -> {
                    deedSinceLastReplanning = true;
                    // A block's own deed is part of its plan row
                    if (plan == null || !deed.belongsToTodaysPlan()) {
                        VillagerDayBehavior behavior = record.behaviors().get(deed.behaviorIndex());
                        placements.add(deedRow(key, deed, behavior.display(), placedAt), placedAt, Tier.RUN, false);
                    }
                }
                case VillagerDayReplanning replanning -> {
                    if (plan != null && deedSinceLastReplanning) {
                        placements.add(DayAgendaRow.Rule.builder()
                                .key(key)
                                .kind(DayAgendaRow.Rule.Kind.NEW_PLAN)
                                .glyph(PageRuleGlyph.QUILL)
                                .time(replanning.adoptedAt())
                                .build(), replanning.adoptedAt(), Tier.REPLAN_RULE, false);
                    }
                    deedSinceLastReplanning = false;
                }
            }
        }

        addRunningRun(progress, agendaDay, placements);
    }

    /**
     * The reason for a replaced plan's block action when supplied, or the run's origin and optional recipient.
     */
    private static DayAgendaRunSecondText runSecondText(ExecutionOrigin origin,
                                                        String reason,
                                                        @Nullable ActionRecipient recipient) {
        if (origin == ExecutionOrigin.PLANNED_BLOCK_ACTION && !reason.isEmpty()) {
            return new DayAgendaRunSecondText.ReplacedPlanReason(reason);
        }
        // Chance and spare-time selections are opportunities, so their rows explain how the run came about
        return new DayAgendaRunSecondText.HowItCameAbout(origin, recipient);
    }

    private static CivilDateTime deedRowTime(VillagerDayDeed deed, long agendaDay) {
        CivilDateTime startedAt = deed.startedAt();
        // A run that began before the day stands at its end, so the day's times read in order
        if (startedAt == null || startedAt.calendarDay() < agendaDay) {
            return deed.endedAt();
        }
        return startedAt;
    }

    private static DayAgendaRow.RunRow deedRow(DayAgendaRowKey key,
                                               VillagerDayDeed deed,
                                               BehaviorDisplayMetadata display,
                                               CivilDateTime time) {
        VillagerDayOutcome outcome = deed.outcome();
        return DayAgendaRow.RunRow.builder()
                .key(key)
                .display(display)
                .time(time)
                .mark(markForOutcome(outcome))
                .statusWords(new DayAgendaRunRowStatusWords.RunRowEnding(outcome,
                        outcome == VillagerDayOutcome.OFF_HOURS ? null : deed.endedAt()))
                .settled(true)
                .secondText(runSecondText(deed.origin(), deed.reason(), deed.recipient()))
                .build();
    }

    /**
     * Adds a run row only for a started run with an origin that has no plan row of its own.
     */
    private static void addRunningRun(@Nullable VillagerDayProgressSnapshot progress,
                                      long agendaDay,
                                      Placements placements) {
        // A prepared action has no origin to explain on the agenda
        if (progress == null || !(progress.now() instanceof VillagerDayNowRun run) || run.origin() == null) {
            return;
        }
        boolean blockActionRunning = progress.standings().stream()
                .anyMatch(standing -> standing.actionStanding()
                        == AgendaActionStanding.RUNNING);
        if (blockActionRunning) {
            return;
        }

        DayAgendaRow row = DayAgendaRow.RunRow.builder()
                .key(DayAgendaRowKey.Fixed.RUNNING_RUN)
                .display(run.display())
                .time(run.startedAt())
                .mark(PageStatusMark.UNDERWAY)
                .statusWords(new DayAgendaRunningSince(run.startedAt()))
                .settled(false)
                .secondText(runSecondText(run.origin(), run.reason(), run.recipient()))
                .build();
        boolean startedBeforeTheDay = run.startedAt().calendarDay() < agendaDay;
        if (startedBeforeTheDay) {
            // Stands first among the runs of the day's first minute while still showing its real start
            placements.addAtMinute(row, agendaDay * MINUTES_PER_DAY, Tier.RUN, true);
        } else {
            placements.add(row, run.startedAt(), Tier.RUN, false);
        }
    }

    /**
     * The index just above the earliest current row, clamped to zero. A current block and any running action can
     * supply that row. With no current row, gives the last row index if every block has resolved or zero otherwise.
     */
    private static int initialFirstRowWithProgress(List<DayAgendaRow> rows,
                                                   VillagerDayProgressSnapshot progress) {
        List<VillagerDayBlockStanding> standings = progress.standings();
        int firstCurrentRow = indexOfKey(rows, DayAgendaRowKey.Fixed.RUNNING_RUN);
        for (int block = 0; block < standings.size(); block++) {
            VillagerDayBlockStanding standing = standings.get(block);
            boolean current = standing.position() == AgendaBlockPosition.CURRENT
                    || standing.actionStanding() == AgendaActionStanding.RUNNING;
            if (!current) {
                continue;
            }
            DayAgendaRowKey key = new DayAgendaRowKey.Block(block);
            int index = indexOfKey(rows, key);
            if (index >= 0 && (firstCurrentRow < 0 || index < firstCurrentRow)) {
                firstCurrentRow = index;
            }
        }
        if (firstCurrentRow >= 0) {
            return Math.max(0, firstCurrentRow - 1);
        }

        boolean everyBlockResolved = standings.stream()
                .allMatch(standing -> standing.position() == AgendaBlockPosition.RESOLVED);
        return everyBlockResolved ? rows.size() - 1 : 0;
    }

    private static int indexOfKey(List<DayAgendaRow> rows, DayAgendaRowKey key) {
        for (int index = 0; index < rows.size(); index++) {
            if (rows.get(index).key().equals(key)) {
                return index;
            }
        }
        return -1;
    }

    /**
     * The displayed clock minute counted across calendar days. Ticks in the same displayed minute on the same day tie.
     */
    private static long displayedMinute(CivilDateTime time) {
        int civilTick = CivilTime.civilFromDayTime(time.dayTime());
        return time.calendarDay() * MINUTES_PER_DAY + CivilTime.displayedMinuteOfDay(civilTick);
    }

    /**
     * A plan row's status. The mark and hover words are both present or both absent.
     */
    private record PlanRowStatus(@Nullable PageStatusMark mark,
                                 @Nullable DayAgendaPlanRowStatusWords words,
                                 boolean settled) {

    }

    /**
     * Display precedence for rows that share a minute, regardless of insertion order.
     */
    private enum Tier {
        WAKE_AND_BEDTIME,
        COVERAGE_NOTE,
        DROPPED_ENTRIES_NOTE,
        REPLAN_RULE,
        PLAN_ROW,
        RUN
    }

    /**
     * Agenda rows with their display positions. Rows in the same tier and displayed minute retain insertion order,
     * with priority rows first.
     */
    private static final class Placements {

        private record Placement(DayAgendaRow row, long minute, Tier tier, int order) {

        }

        private static final Comparator<Placement> DISPLAY_ORDER = Comparator
                .comparingLong(Placement::minute)
                .thenComparing(Placement::tier)
                .thenComparingInt(Placement::order);

        private final List<Placement> placements = new ArrayList<>();

        void add(DayAgendaRow row, CivilDateTime time, Tier tier, boolean firstInTier) {
            this.addAtMinute(row, displayedMinute(time), tier, firstInTier);
        }

        void addAtMinute(DayAgendaRow row, long minute, Tier tier, boolean firstInTier) {
            int order = firstInTier ? -1 : this.placements.size();
            this.placements.add(new Placement(row, minute, tier, order));
        }

        List<DayAgendaRow> sortedRows() {
            return this.placements.stream()
                    .sorted(DISPLAY_ORDER)
                    .map(Placement::row)
                    .collect(Collectors.toCollection(ArrayList::new));
        }

    }

}
