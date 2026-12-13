package dev.breezes.settlements.domain.ai.execution;

/**
 * A day record entry holding one ended action, unchanged.
 */
public record DayRecordDeed(int sequence, EndedAction endedAction) implements DayRecordEntry {
}
