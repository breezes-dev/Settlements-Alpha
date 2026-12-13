package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayOutcome;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;

import javax.annotation.Nullable;

/**
 * The status a run row describes on hover.
 */
@ClientSide
public sealed interface DayAgendaRunRowStatusWords
        permits DayAgendaRunRowStatusWords.RunRowEnding, DayAgendaRunningSince {

    /**
     * How the run ended or was given up.
     *
     * @param outcome how the run ended or was given up
     * @param endedAt when the run ended or was given up, or null for OFF_HOURS
     */
    record RunRowEnding(VillagerDayOutcome outcome, @Nullable CivilDateTime endedAt)
            implements DayAgendaRunRowStatusWords {

    }

}
