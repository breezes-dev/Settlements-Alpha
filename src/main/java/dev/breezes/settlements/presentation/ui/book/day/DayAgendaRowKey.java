package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;

/**
 * A value-based identity for an agenda row. The same row keeps its key across rebuilds.
 */
@ClientSide
public sealed interface DayAgendaRowKey {

    /**
     * Rows that occur at most once in an agenda.
     */
    enum Fixed implements DayAgendaRowKey {
        UP,
        BED,
        NOTHING_PLANNED,
        NO_PLAN,
        COVERAGE,
        DROPPED_ENTRIES,
        RUNNING_RUN
    }

    /**
     * The row of the plan's block at the given index.
     */
    record Block(int index) implements DayAgendaRowKey {

    }

    /**
     * The row of a recorded entry, named by its record's epoch and its own sequence number so that a restarted record
     * never shares a key with the one before it.
     */
    record RecordEntry(int epoch, int sequence) implements DayAgendaRowKey {

    }

}
