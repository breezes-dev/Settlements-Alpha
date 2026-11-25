package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import org.apache.commons.lang3.Validate;

/**
 * A foreground run that has ended, including actions without a catalog behavior.
 * Simulation timestamps are in ticks, and the end cannot precede the start.
 */
public record EndedForegroundRun(ExecutionOrigin origin, long startedAtGameTime, long endedAtGameTime) {

    public EndedForegroundRun {
        Validate.notNull(origin, "Ended foreground run origin must not be null");
        Validate.isTrue(endedAtGameTime >= startedAtGameTime,
                "Ended foreground run must not end (%d) before it starts (%d)", endedAtGameTime, startedAtGameTime);
    }

}
