package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.world.CivilDateTime;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * An idle state, with no action running.
 *
 * @param since when the change to this state was first observed, or null if its start is unknown, including when
 *              the villager was already in this state at the first observation
 */
@Builder
public record VillagerDayNowIdle(VillagerDayIdleActivity activity, @Nullable CivilDateTime since)
        implements VillagerDayNow {

    public VillagerDayNowIdle {
        Validate.notNull(activity, "Day idle state activity must not be null");
    }

}
