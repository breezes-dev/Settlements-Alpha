package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.world.CivilDateTime;

/**
 * A day record entry marking when the villager adopted another plan on the calendar day of its previous adoption.
 */
public record DayRecordReplanning(int sequence, CivilDateTime adoptedAt) implements DayRecordEntry {
}
