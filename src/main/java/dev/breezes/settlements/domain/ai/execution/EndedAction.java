package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.ai.planning.invocation.AgendaInvocation;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * An immutable record of an intended catalog action's ending. A recipient is present only if the action started.
 *
 * @param outcome            how the action ended
 * @param reason             the villager's reason, up to {@link AgendaInvocation#MAX_REASON_CODE_POINTS} code points.
 *                           Use an empty string when none was given.
 * @param recipient          whom the action was for, or null when no recipient was recorded
 * @param installationSerial the positive serial of the agenda installation for a planned origin, or
 *                           {@link #NO_INSTALLATION_SERIAL} for a situational origin
 */
@Builder
public record EndedAction(ExecutionOutcome outcome,
                          String reason,
                          @Nullable ActionRecipient recipient,
                          int installationSerial) {

    public static final int NO_INSTALLATION_SERIAL = 0;

    public EndedAction {
        Validate.notNull(outcome, "Ended action outcome must not be null");
        Validate.notNull(reason, "Ended action reason must not be null for %s", outcome.behaviorKey());
        Validate.isTrue(AgendaInvocation.isReasonWithinLimit(reason),
                "Ended action reason for %s must be at most %d code points", outcome.behaviorKey(),
                AgendaInvocation.MAX_REASON_CODE_POINTS);
        boolean planned = outcome.origin() != ExecutionOrigin.SITUATIONAL;
        Validate.isTrue(planned ? installationSerial > 0 : installationSerial == NO_INSTALLATION_SERIAL,
                "Ended action for %s must have an installation serial exactly when its origin is planned, "
                        + "not origin %s with serial %d", outcome.behaviorKey(), outcome.origin(), installationSerial);
        Validate.isTrue(recipient == null || outcome.startedAt() != null,
                "Ended action for %s never started, so it must not have a recipient", outcome.behaviorKey());
    }

}
