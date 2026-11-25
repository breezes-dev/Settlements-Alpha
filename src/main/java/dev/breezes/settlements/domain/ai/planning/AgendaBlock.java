package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.GameTicks;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * An anchored agenda block with at most one authored behavior. Gap filling follows that behavior, or begins at the
 * anchor when no behavior is specified.
 *
 * @param at                  exact start anchor on the planned day
 * @param action              behavior to attempt from the anchor, or null for a block with only gap filling
 * @param gapFilling          policy for filling the remaining time after the action, or all block time if the action is absent
 * @param maxLatenessMinutes  allowance for ordinary work already running at the anchor, in civil minutes, from 0 through
 *                            LONGEST_MAX_LATENESS_MINUTES. Zero requires a stop at the anchor.
 * @param backgroundIntention background activity while no foreground action runs, or null to use the derived rhythm
 */
@Builder
public record AgendaBlock(
        CivilTimeOfDay at,
        @Nullable BehaviorInvocation action,
        AgendaGapFilling gapFilling,
        int maxLatenessMinutes,
        @Nullable DayPlanActivityContext backgroundIntention
) {

    /**
     * Default allowance for work already running at a block's anchor, in civil minutes.
     */
    public static final int DEFAULT_MAX_LATENESS_MINUTES = 30;

    /**
     * Maximum accepted lateness allowance, in civil minutes.
     */
    public static final int LONGEST_MAX_LATENESS_MINUTES = 120;

    public AgendaBlock {
        Validate.notNull(at, "Agenda block anchor must not be null");
        Validate.notNull(gapFilling, "Agenda block gap filling must not be null at %s", at);

        Validate.isTrue(maxLatenessMinutes >= 0 && maxLatenessMinutes <= LONGEST_MAX_LATENESS_MINUTES,
                "Agenda block maximum lateness at %s must be between 0 and %d civil minutes, not %d",
                at, LONGEST_MAX_LATENESS_MINUTES, maxLatenessMinutes);
    }

    /**
     * Returns the maximum lateness converted to a duration on the civil clock. Fractional ticks are truncated. Each
     * call may allocate.
     */
    public GameTicks maxLateness() {
        return GameTicks.minutes(this.maxLatenessMinutes);
    }

    /**
     * Builds agenda blocks, using DEFAULT_MAX_LATENESS_MINUTES when lateness is omitted.
     */
    public static class AgendaBlockBuilder {

        // Lombok preserves this initializer; its generated int field would otherwise default to strict lateness
        private int maxLatenessMinutes = DEFAULT_MAX_LATENESS_MINUTES;

    }

}
