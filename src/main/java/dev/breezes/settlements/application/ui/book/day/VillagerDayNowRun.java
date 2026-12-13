package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * An action the villager is running.
 *
 * @param display   the action's display name key and icon, each within {@link VillagerDayLimits#MAX_KEY_LENGTH} chars
 *                  in text form
 * @param origin    how the run came about, or null for a prepared action
 * @param recipient whom the run is for, or null if absent. A present recipient's type id and name must fit their
 *                  respective wire limits.
 * @param reason    why the villager runs it, empty for a prepared action or when no reason was given, at most
 *                  {@link VillagerDayLimits#MAX_REASON_LENGTH} chars
 */
@Builder
public record VillagerDayNowRun(
        BehaviorDisplayMetadata display,
        CivilDateTime startedAt,
        @Nullable ExecutionOrigin origin,
        @Nullable ActionRecipient recipient,
        String reason
) implements VillagerDayNow {

    public VillagerDayNowRun {
        Validate.notNull(display, "Day running action display must not be null");
        VillagerDayLimits.requireDisplayWithinLimits(display, "Day running action");
        Validate.notNull(startedAt, "Day running action start must not be null");
        Validate.notNull(reason, "Day running action reason must not be null");
        Validate.isTrue(reason.length() <= VillagerDayLimits.MAX_REASON_LENGTH,
                "Day running action reason must be at most %d chars", VillagerDayLimits.MAX_REASON_LENGTH);
        Validate.isTrue(origin != null || reason.isEmpty(),
                "Day running action with no origin, a prepared action, must have an empty reason");
        if (recipient != null) {
            VillagerDayLimits.requireRecipientWithinLimits(recipient, "Day running action");
        }
    }

}
