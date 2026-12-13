package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * The standing of a plan block and its action, if it has one. Actions skipped at installation are on resolved
 * blocks, waiting actions are on the current block, and running actions are on current or resolved blocks.
 *
 * @param actionStanding  how the block's action stands, or null for a block without an action
 * @param actionStartedAt the start time for a running action or an ended action that started, otherwise null
 * @param outcome         how the action ended, required for ENDED and null otherwise
 * @param actionEndedAt   when the action ended or was given up, required for ENDED and null otherwise
 */
@Builder
public record VillagerDayBlockStanding(
        AgendaBlockPosition position,
        @Nullable AgendaActionStanding actionStanding,
        @Nullable CivilDateTime actionStartedAt,
        @Nullable VillagerDayOutcome outcome,
        @Nullable CivilDateTime actionEndedAt
) {

    public VillagerDayBlockStanding {
        Validate.notNull(position, "Day block standing position must not be null");
        Validate.isTrue(actionStanding != AgendaActionStanding.SKIPPED_AT_INSTALLATION
                        || position == AgendaBlockPosition.RESOLVED,
                "Day block standing skipped at installation must be resolved, not %s", position);
        Validate.isTrue(actionStanding != AgendaActionStanding.WAITING
                        || position == AgendaBlockPosition.CURRENT,
                "Day block standing waiting must be current, not %s", position);
        Validate.isTrue(actionStanding != AgendaActionStanding.RUNNING
                        || position != AgendaBlockPosition.AHEAD,
                "Day block standing running must not be ahead");
        boolean ended = actionStanding == AgendaActionStanding.ENDED;
        Validate.isTrue(ended == (outcome != null) && ended == (actionEndedAt != null),
                "Day block standing must have an outcome and an end exactly when its action ended, "
                        + "not standing %s with outcome %s and end %s", actionStanding, outcome, actionEndedAt);
        boolean started = actionStanding == AgendaActionStanding.RUNNING
                || (ended && outcome.impliesActionStarted());
        Validate.isTrue(started == (actionStartedAt != null),
                "Day block standing must have a start exactly while its action runs or after it ended having "
                        + "started, not standing %s with outcome %s and start %s",
                actionStanding, outcome, actionStartedAt);
    }

}
