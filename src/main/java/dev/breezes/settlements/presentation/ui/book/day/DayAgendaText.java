package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.time.CivilTime;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The words of the Day agenda: translatable text for its heading and for each kind of status, rule, and note. Times
 * are 24-hour clock readings in every language.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DayAgendaText {

    private static final String KEY_PREFIX = "ui.settlements.book.day.";

    /**
     * The agenda's heading: the plan day's type, such as "Agenda: Work", or "Agenda" alone with no plan. Whoever wrote
     * the plan, the heading reads the same.
     */
    static Component headingText(@Nullable VillagerDayPlan plan) {
        if (plan == null) {
            return Component.translatable(KEY_PREFIX + "agenda.heading");
        }
        String dayType = switch (plan.dayType()) {
            case WORK_DAY -> "day_type.work";
            case REST_DAY -> "day_type.rest";
        };
        return Component.translatable(KEY_PREFIX + "agenda.heading_with_day_type",
                Component.translatable(KEY_PREFIX + dayType));
    }

    /**
     * The clock reading of the moment, as HH:MM.
     */
    static String clockText(@Nonnull CivilDateTime time) {
        return CivilTime.formatClock(CivilTime.civilFromDayTime(time.dayTime()));
    }

    /**
     * The hover words of a plan row: when it was planned for, then, on the next line, how it stands.
     * The standing is omitted when the row makes no claim.
     */
    static Component planRowHoverText(@Nonnull DayAgendaRow.PlanRow row) {
        Component plannedFor = Component.translatable(KEY_PREFIX + "hover.planned_for", clockText(row.plannedFor()));
        if (row.statusWords() == null) {
            return plannedFor;
        }
        return Component.empty().append(plannedFor).append("\n").append(planRowStatusText(row.statusWords()));
    }

    /**
     * The hover words of a run row: how the run stands.
     */
    static Component runRowHoverText(@Nonnull DayAgendaRow.RunRow row) {
        return switch (row.statusWords()) {
            case DayAgendaRunningSince running -> runningSinceText(running);
            case DayAgendaRunRowStatusWords.RunRowEnding ending -> runRowEndingText(ending);
        };
    }

    /**
     * A centered rule's label, such as "Up · 06:10".
     */
    static Component ruleLabel(@Nonnull DayAgendaRow.Rule rule) {
        String name = switch (rule.kind()) {
            case UP -> "rule.up";
            case BED -> "rule.bed";
            case NEW_PLAN -> "rule.new_plan";
            case BLOCK -> rule.intention() == null ? "rule.spare" : switch (rule.intention()) {
                case WORK -> "rule.work";
                case MEET -> "rule.meet";
                case IDLE -> "rule.idle";
                case REST -> "rule.rest";
            };
        };
        return Component.translatable(KEY_PREFIX + "rule", Component.translatable(KEY_PREFIX + name),
                clockText(rule.time()));
    }

    static Component noteText(@Nonnull DayAgendaRow.Note note) {
        return switch (note.kind()) {
            case NOTHING_PLANNED -> Component.translatable(KEY_PREFIX + "agenda.nothing_planned");
            case NO_PLAN_FOR_TODAY -> Component.translatable(KEY_PREFIX + "agenda.no_plan");
            case RECORDING_BEGAN -> Component.translatable(KEY_PREFIX + "agenda.coverage", clockText(note.time()));
            case EARLIER_ENTRIES_DROPPED -> Component.translatable(KEY_PREFIX + "agenda.dropped");
        };
    }

    /**
     * How a run came about, without a recipient.
     */
    static Component originText(@Nonnull ExecutionOrigin origin) {
        return Component.translatable(KEY_PREFIX + "origin." + originName(origin));
    }

    /**
     * How a run came about, led by the recipient's name.
     */
    static Component originWithRecipientText(@Nonnull ExecutionOrigin origin, @Nonnull String recipientName) {
        return Component.translatable(KEY_PREFIX + "origin_with_recipient." + originName(origin), recipientName);
    }

    private static String originName(ExecutionOrigin origin) {
        return switch (origin) {
            case PLANNED_BLOCK_ACTION -> "planned";
            case PLANNED_GAP_FILLING -> "spare_time";
            case SITUATIONAL -> "came_up";
        };
    }

    private static Component planRowStatusText(DayAgendaPlanRowStatusWords words) {
        return switch (words) {
            case DayAgendaPlanRowStatusWords.ComingUp ignored -> Component.translatable(KEY_PREFIX + "hover.coming_up");
            case DayAgendaPlanRowStatusWords.Waiting ignored -> Component.translatable(KEY_PREFIX + "hover.waiting");
            case DayAgendaRunningSince running -> runningSinceText(running);
            case DayAgendaPlanRowStatusWords.PlanRowEnding ending -> planRowEndingText(ending);
        };
    }

    private static Component runningSinceText(DayAgendaRunningSince running) {
        return Component.translatable(KEY_PREFIX + "hover.running_since", clockText(running.since()));
    }

    private static Component planRowEndingText(DayAgendaPlanRowStatusWords.PlanRowEnding ending) {
        return switch (ending.outcome()) {
            case FINISHED -> {
                Validate.validState(ending.endedAt() != null, "A finished plan row has an end time");
                yield Component.translatable(KEY_PREFIX + "hover.ended_at", clockText(ending.endedAt()));
            }
            case CUT_SHORT -> Component.translatable(KEY_PREFIX + "hover.cut_short");
            case INTERRUPTED -> Component.translatable(KEY_PREFIX + "hover.interrupted");
            case STOPPED -> Component.translatable(KEY_PREFIX + "hover.stopped");
            case NO_TIME -> Component.translatable(KEY_PREFIX + "hover.no_time");
            case OFF_HOURS -> Component.translatable(KEY_PREFIX + "hover.off_hours");
            case SKIPPED -> Component.translatable(KEY_PREFIX + "hover.skipped");
            case COULD_NOT -> Component.translatable(KEY_PREFIX + "hover.could_not");
        };
    }

    private static Component runRowEndingText(DayAgendaRunRowStatusWords.RunRowEnding ending) {
        VillagerDayOutcome outcome = ending.outcome();
        if (outcome == VillagerDayOutcome.OFF_HOURS) {
            return Component.translatable(KEY_PREFIX + "hover.outside_waking_hours");
        }
        Validate.validState(ending.endedAt() != null, "A run row ending other than off hours has an end time");
        String key = switch (outcome) {
            case FINISHED -> "hover.ended_at";
            case CUT_SHORT -> "hover.cut_short_at";
            case INTERRUPTED -> "hover.interrupted_at";
            case STOPPED -> "hover.stopped_at";
            case NO_TIME -> "hover.not_started_by";
            case SKIPPED -> "hover.skipped_at";
            case COULD_NOT -> "hover.could_not_at";
            case OFF_HOURS -> throw new IllegalStateException("Handled above");
        };
        return Component.translatable(KEY_PREFIX + key, clockText(ending.endedAt()));
    }

}
