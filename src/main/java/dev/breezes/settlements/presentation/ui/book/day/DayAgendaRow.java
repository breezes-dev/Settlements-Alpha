package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.planning.BackgroundActivity;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.presentation.ui.pages.PageRuleGlyph;
import dev.breezes.settlements.presentation.ui.pages.PageStatusMark;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * One row of the Day agenda. Rows describe content without resolving labels or sprites.
 */
@ClientSide
public sealed interface DayAgendaRow {

    /**
     * The row's identity within its list.
     */
    DayAgendaRowKey key();

    /**
     * A table row for a planned block action. Its status mark and hover words are both present or both absent.
     *
     * @param display     the action's name and icon
     * @param plannedFor  the block's anchor, even after the action starts or ends
     * @param mark        the action's status mark, or null when the row makes no status claim
     * @param statusWords the hover words following the planned time
     * @param reason      the action's reason, empty when it has none
     * @param settled     whether the action has settled and its name has secondary emphasis
     */
    @Builder
    record PlanRow(
            DayAgendaRowKey key,
            BehaviorDisplayMetadata display,
            CivilDateTime plannedFor,
            @Nullable PageStatusMark mark,
            @Nullable DayAgendaPlanRowStatusWords statusWords,
            String reason,
            boolean settled
    ) implements DayAgendaRow {

        public PlanRow {
            Validate.notNull(key, "A plan row needs its key");
            Validate.notNull(display, "A plan row needs its display");
            Validate.notNull(plannedFor, "A plan row needs its planned time");
            Validate.notNull(reason, "A plan row's reason must not be null");
            Validate.isTrue((mark == null) == (statusWords == null),
                    "A plan row has a mark exactly when it has status words");
        }

    }

    /**
     * A table row for a run or miss outside the current plan's block actions.
     *
     * @param display     the run's name and icon
     * @param time        the run's start if it is still running or started on or after the agenda's day, otherwise
     *                    when it ended or was given up
     * @param mark        how the run stands
     * @param statusWords the hover words for the mark and the time
     * @param settled     whether the run has ended and its name has secondary emphasis
     * @param secondText  what the row's second line says
     */
    @Builder
    record RunRow(
            DayAgendaRowKey key,
            BehaviorDisplayMetadata display,
            CivilDateTime time,
            PageStatusMark mark,
            DayAgendaRunRowStatusWords statusWords,
            boolean settled,
            DayAgendaRunSecondText secondText
    ) implements DayAgendaRow {

        public RunRow {
            Validate.notNull(key, "A run row needs its key");
            Validate.notNull(display, "A run row needs its display");
            Validate.notNull(time, "A run row needs its time");
            Validate.notNull(mark, "A run row needs its mark");
            Validate.notNull(statusWords, "A run row needs its status words");
            Validate.notNull(secondText, "A run row needs its second text");
        }

    }

    /**
     * A centered rule: the wake, the bedtime, a block without an action, or a replacement of the plan.
     *
     * @param kind      what the rule marks
     * @param intention the block's intention for a rule of kind BLOCK, null for spare time and for every other kind
     * @param glyph     the rule's glyph
     * @param time      the time the rule shows
     */
    @Builder
    record Rule(
            DayAgendaRowKey key,
            Kind kind,
            @Nullable BackgroundActivity intention,
            PageRuleGlyph glyph,
            CivilDateTime time
    ) implements DayAgendaRow {

        public Rule {
            Validate.notNull(key, "A rule needs its key");
            Validate.notNull(kind, "A rule needs its kind");
            Validate.notNull(glyph, "A rule needs its glyph");
            Validate.notNull(time, "A rule needs its time");
            Validate.isTrue(intention == null || kind == Kind.BLOCK, "Only a block rule has an intention");
        }

        public enum Kind {
            UP,
            BED,
            BLOCK,
            NEW_PLAN
        }

    }

    /**
     * A one-line note.
     *
     * @param kind what the note says
     * @param time the time the note shows, present exactly for the coverage note
     */
    @Builder
    record Note(DayAgendaRowKey key, Kind kind, @Nullable CivilDateTime time) implements DayAgendaRow {

        public Note {
            Validate.notNull(key, "A note needs its key");
            Validate.notNull(kind, "A note needs its kind");
            Validate.isTrue((time != null) == (kind == Kind.RECORDING_BEGAN),
                    "A note shows a time exactly when it is the coverage note");
        }

        public enum Kind {
            NOTHING_PLANNED,
            NO_PLAN_FOR_TODAY,
            RECORDING_BEGAN,
            EARLIER_ENTRIES_DROPPED
        }

    }

}
