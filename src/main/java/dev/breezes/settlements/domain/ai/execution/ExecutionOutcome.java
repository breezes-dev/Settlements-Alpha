package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * The immutable record of how one intended action ended, whether it started.
 *
 * @param behaviorKey            the intended catalog behavior
 * @param origin                 where the intended action came from
 * @param situationalTier        the admitting rule's tier; present exactly when the origin is SITUATIONAL
 * @param startedAt              when the action started; present exactly when the ending reason implies it started
 * @param endedAt                when the action ended or was given up; after a clock rewind it can precede startedAt
 * @param endingReason           why the action ended; START_WINDOW_EXPIRED only for a planned origin
 * @param startWindowExpiryCause what the occurrence was waiting on when its start window ran out; present exactly
 *                               when the ending reason is START_WINDOW_EXPIRED
 * @param displacingBehaviorKey  the behavior that displaced this one; null unless the ending reason is
 *                               DISPLACED_BY_ANOTHER_ACTION, and also null when the displacing action is not a
 *                               catalog behavior
 */
@Builder
public record ExecutionOutcome(
        BehaviorKey behaviorKey,
        ExecutionOrigin origin,
        @Nullable SituationalTier situationalTier,
        @Nullable CivilDateTime startedAt,
        CivilDateTime endedAt,
        ExecutionEndingReason endingReason,
        @Nullable StartWindowExpiryCause startWindowExpiryCause,
        @Nullable BehaviorKey displacingBehaviorKey
) {

    public ExecutionOutcome {
        Validate.notNull(behaviorKey, "Execution outcome behavior key must not be null");
        Validate.isTrue(!behaviorKey.id().equals(AmbientInvocation.ID),
                "Execution outcome behavior key '%s' is reserved for ambient invocations", behaviorKey);
        Validate.notNull(origin, "Execution outcome origin must not be null for %s", behaviorKey);
        Validate.isTrue((origin == ExecutionOrigin.SITUATIONAL) == (situationalTier != null),
                "Execution outcome for %s must have a situational tier exactly when its origin is situational, "
                        + "not origin %s with tier %s", behaviorKey, origin, situationalTier);
        Validate.notNull(endedAt, "Execution outcome end must not be null for %s", behaviorKey);
        Validate.notNull(endingReason, "Execution outcome ending reason must not be null for %s", behaviorKey);
        Validate.isTrue(endingReason.impliesActionStarted() == (startedAt != null),
                "Execution outcome for %s must have a start exactly when ending reason %s implies it started",
                behaviorKey, endingReason);
        boolean startWindowExpired = endingReason == ExecutionEndingReason.START_WINDOW_EXPIRED;
        Validate.isTrue(startWindowExpired == (startWindowExpiryCause != null),
                "Execution outcome for %s must have an expiry cause exactly when its start window expired, "
                        + "not ending reason %s with cause %s", behaviorKey, endingReason, startWindowExpiryCause);
        Validate.isTrue(!startWindowExpired || origin != ExecutionOrigin.SITUATIONAL,
                "Execution outcome for %s cannot have an expired start window with a situational origin", behaviorKey);
        Validate.isTrue(displacingBehaviorKey == null
                        || endingReason == ExecutionEndingReason.DISPLACED_BY_ANOTHER_ACTION,
                "Execution outcome for %s names displacing behavior %s but ended for %s",
                behaviorKey, displacingBehaviorKey, endingReason);
    }

}
