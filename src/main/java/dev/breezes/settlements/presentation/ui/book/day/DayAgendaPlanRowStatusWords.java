package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;

import javax.annotation.Nullable;

/**
 * The status a plan row describes on hover, after the planned time.
 */
@ClientSide
public sealed interface DayAgendaPlanRowStatusWords
        permits DayAgendaPlanRowStatusWords.ComingUp, DayAgendaPlanRowStatusWords.Waiting,
        DayAgendaPlanRowStatusWords.PlanRowEnding, DayAgendaRunningSince {

    /**
     * The action has not started and is not yet due.
     */
    record ComingUp() implements DayAgendaPlanRowStatusWords {

    }

    /**
     * A current block's action is in its start window and has yet to start.
     */
    record Waiting() implements DayAgendaPlanRowStatusWords {

    }

    /**
     * How the action settled, including when its window had no waking hours.
     *
     * @param outcome how the action settled
     * @param endedAt when the action ended for a finished action, otherwise null
     */
    record PlanRowEnding(VillagerDayOutcome outcome, @Nullable CivilDateTime endedAt)
            implements DayAgendaPlanRowStatusWords {

    }

}
