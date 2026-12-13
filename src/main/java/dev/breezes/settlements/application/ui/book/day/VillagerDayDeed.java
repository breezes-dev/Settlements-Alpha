package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * An action that ended or was given up before it started. An action that never started is a planned block action.
 *
 * @param behaviorIndex       nonnegative index into the record's behavior table
 * @param startedAt           the start time if the outcome implies the action started, otherwise null
 * @param endedAt             when the action ended, or when it was given up if it never started
 * @param recipient           whom a started action was for, or null if absent. A present recipient's type id and
 *                            name must fit their respective wire limits.
 * @param belongsToTodaysPlan whether this was a block action in today's installed plan, true only for a planned block
 *                            action
 * @param reason              the block's reason for a planned block action outside today's installed plan, empty if
 *                            absent or for any other deed, at most {@link VillagerDayLimits#MAX_REASON_LENGTH} chars
 */
@Builder
public record VillagerDayDeed(
        int behaviorIndex,
        ExecutionOrigin origin,
        VillagerDayOutcome outcome,
        @Nullable CivilDateTime startedAt,
        CivilDateTime endedAt,
        @Nullable ActionRecipient recipient,
        boolean belongsToTodaysPlan,
        String reason
) implements VillagerDayRecordEntry {

    public VillagerDayDeed {
        Validate.isTrue(behaviorIndex >= 0, "Day deed behavior index must not be negative");
        Validate.notNull(origin, "Day deed origin must not be null");
        Validate.notNull(outcome, "Day deed outcome must not be null");
        Validate.notNull(endedAt, "Day deed end must not be null");
        Validate.notNull(reason, "Day deed reason must not be null");
        Validate.isTrue(reason.length() <= VillagerDayLimits.MAX_REASON_LENGTH,
                "Day deed reason must be at most %d chars", VillagerDayLimits.MAX_REASON_LENGTH);
        Validate.isTrue(outcome.impliesActionStarted() == (startedAt != null),
                "Day deed must have a start exactly when its outcome implies it started, not outcome %s with "
                        + "start %s", outcome, startedAt);
        Validate.isTrue(recipient == null || startedAt != null,
                "Day deed that never started must not have a recipient");
        if (recipient != null) {
            VillagerDayLimits.requireRecipientWithinLimits(recipient, "Day deed");
        }
        boolean planned = origin == ExecutionOrigin.PLANNED_BLOCK_ACTION;
        Validate.isTrue(outcome.impliesActionStarted() || planned,
                "Day deed that never started must be a planned block action, not origin %s", origin);
        Validate.isTrue(planned || !belongsToTodaysPlan,
                "Day deed that is not a planned block action must not belong to today's installed plan");
        Validate.isTrue(reason.isEmpty() || (planned && !belongsToTodaysPlan),
                "Day deed must have a reason only when it is a planned block action outside today's installed plan");
    }

}
