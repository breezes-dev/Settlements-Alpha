package dev.breezes.settlements.application.ui.book.day;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

/**
 * A villager's intended behavior and its optional explanation.
 *
 * @param behaviorIndex nonnegative index into the owning snapshot's behavior table
 * @param reason        why the villager intends it, empty when none was given, at most
 *                      {@link VillagerDayLimits#MAX_REASON_LENGTH} chars
 */
@Builder
public record VillagerDayIntendedBehavior(int behaviorIndex, String reason) {

    public VillagerDayIntendedBehavior {
        Validate.isTrue(behaviorIndex >= 0, "Day intended behavior index must not be negative");
        Validate.notNull(reason, "Day intended behavior reason must not be null");
        Validate.isTrue(reason.length() <= VillagerDayLimits.MAX_REASON_LENGTH,
                "Day intended behavior reason must be at most %d chars", VillagerDayLimits.MAX_REASON_LENGTH);
    }

}
