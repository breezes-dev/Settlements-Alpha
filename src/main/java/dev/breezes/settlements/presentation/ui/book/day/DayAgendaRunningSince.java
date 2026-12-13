package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;

/**
 * The status of a row whose action is running, which a plan row and a run row describe alike.
 *
 * @param since when the action started
 */
@ClientSide
public record DayAgendaRunningSince(CivilDateTime since)
        implements DayAgendaPlanRowStatusWords, DayAgendaRunRowStatusWords {

}
