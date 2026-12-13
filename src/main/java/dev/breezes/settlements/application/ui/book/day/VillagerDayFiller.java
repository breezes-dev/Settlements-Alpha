package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import org.apache.commons.lang3.Validate;

import java.util.List;

/**
 * How a block's spare time is filled. It has no entries exactly when its mode is
 * {@link AgendaGapFillingMode#AMBIENT}.
 *
 * @param entries at most {@link VillagerDayLimits#MAX_FILLER_ENTRIES}, copied into an immutable list
 */
public record VillagerDayFiller(AgendaGapFillingMode mode, List<VillagerDayFillerEntry> entries) {

    public VillagerDayFiller {
        Validate.notNull(mode, "Day filler mode must not be null");
        Validate.noNullElements(entries, "Day filler entries must not contain null");
        Validate.isTrue(entries.size() <= VillagerDayLimits.MAX_FILLER_ENTRIES,
                "Day filler must have at most %d entries, not %d",
                VillagerDayLimits.MAX_FILLER_ENTRIES, entries.size());
        Validate.isTrue((mode == AgendaGapFillingMode.AMBIENT) == entries.isEmpty(),
                "Day filler must have entries exactly when its mode is not AMBIENT, not mode %s with %d entries",
                mode, entries.size());
        entries = List.copyOf(entries);
    }

    public static VillagerDayFiller ambientOnly() {
        return new VillagerDayFiller(AgendaGapFillingMode.AMBIENT, List.of());
    }

}
