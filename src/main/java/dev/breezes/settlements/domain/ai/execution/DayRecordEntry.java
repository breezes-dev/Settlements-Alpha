package dev.breezes.settlements.domain.ai.execution;

/**
 * One entry of a villager's day record.
 */
public sealed interface DayRecordEntry permits DayRecordDeed, DayRecordReplanning {

    /**
     * The entry's zero-based sequence number. Unique within a record epoch and unchanged when entries are dropped.
     */
    int sequence();

}
