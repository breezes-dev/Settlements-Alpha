package dev.breezes.settlements.domain.ai.planning.invocation;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.GameTicks;
import org.apache.commons.lang3.Validate;

/**
 * A request for ambient time in an agenda block, with no catalog behavior.
 * The requested minimum duration is subject to the block ending first.
 *
 * @param reason             the villager's explanation, possibly empty
 * @param minimumGameMinutes minimum duration in whole game minutes, between SHORTEST_MINIMUM_GAME_MINUTES and
 *                           LONGEST_MINIMUM_GAME_MINUTES inclusive
 */
public record AmbientInvocation(String reason, int minimumGameMinutes) implements AgendaInvocation {

    /**
     * Identifier reserved for ambient invocations.
     */
    public static final String ID = "ambient";

    /**
     * Shortest minimum duration an ambient invocation accepts, in game minutes.
     */
    public static final int SHORTEST_MINIMUM_GAME_MINUTES = 10;

    /**
     * Longest minimum duration an ambient invocation accepts, in game minutes.
     */
    public static final int LONGEST_MINIMUM_GAME_MINUTES = 720;

    public AmbientInvocation {
        Validate.notNull(reason, "Ambient invocation reason must not be null");
        Validate.isTrue(AgendaInvocation.isReasonWithinLimit(reason),
                "Ambient invocation reason must be at most %d code points", MAX_REASON_CODE_POINTS);
        Validate.isTrue(isMinimumGameMinutesWithinBounds(minimumGameMinutes),
                "Ambient invocation minimum duration must be between %d and %d game minutes, not %d",
                SHORTEST_MINIMUM_GAME_MINUTES, LONGEST_MINIMUM_GAME_MINUTES, minimumGameMinutes);
    }

    public static boolean isMinimumGameMinutesWithinBounds(int minimumGameMinutes) {
        return minimumGameMinutes >= SHORTEST_MINIMUM_GAME_MINUTES && minimumGameMinutes <= LONGEST_MINIMUM_GAME_MINUTES;
    }

    /**
     * Returns the minimum duration converted at the game clock's rate to simulation ticks, independent of daylight
     * progression. Fractional ticks are truncated. Each call may allocate.
     */
    public ClockTicks minimumDuration() {
        return GameTicks.minutes(this.minimumGameMinutes).asClockTicks();
    }

}
