package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.world.CivilDateTime;
import org.apache.commons.lang3.Validate;

/**
 * The villager's plan for the day was replaced.
 *
 * @param adoptedAt when the new plan was adopted
 */
public record VillagerDayReplanning(CivilDateTime adoptedAt) implements VillagerDayRecordEntry {

    public VillagerDayReplanning {
        Validate.notNull(adoptedAt, "Day replanning adoption time must not be null");
    }

}
