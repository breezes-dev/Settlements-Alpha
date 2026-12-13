package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import org.apache.commons.lang3.Validate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * An immutable agenda with distinct row keys.
 *
 * @param rows            non-null rows in display order, copied on construction
 * @param initialFirstRow the requested first row index, or zero for an empty agenda
 */
@ClientSide
public record DayAgenda(List<DayAgendaRow> rows, int initialFirstRow) {

    public DayAgenda {
        Validate.noNullElements(rows, "Agenda rows must not contain null");
        Set<DayAgendaRowKey> keys = new HashSet<>();
        for (DayAgendaRow row : rows) {
            Validate.isTrue(keys.add(row.key()), "Agenda row keys must be distinct, but %s repeats", row.key());
        }
        Validate.isTrue(initialFirstRow >= 0 && initialFirstRow <= Math.max(0, rows.size() - 1),
                "Agenda initial first row %d must index one of its %d rows", initialFirstRow, rows.size());
        rows = List.copyOf(rows);
    }

}
