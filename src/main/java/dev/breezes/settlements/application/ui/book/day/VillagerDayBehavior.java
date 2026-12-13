package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

/**
 * A catalog behavior's identity and display information.
 *
 * @param behaviorKey the catalog key
 * @param display     the display name key and icon, each within {@link VillagerDayLimits#MAX_KEY_LENGTH} chars in
 *                    text form
 */
@Builder
public record VillagerDayBehavior(BehaviorKey behaviorKey, BehaviorDisplayMetadata display) {

    public VillagerDayBehavior {
        Validate.notNull(behaviorKey, "Day behavior key must not be null");
        Validate.notNull(display, "Day behavior display must not be null");
        VillagerDayLimits.requireDisplayWithinLimits(display, "Day behavior");
    }

}
