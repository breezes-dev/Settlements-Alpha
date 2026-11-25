package dev.breezes.settlements.application.ai.inference.plan;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.planning.PlanningGeneration;
import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorOption;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import java.util.Map;

/**
 * What the mod recorded about one villager's PLAN request when it was sent, which that villager's response line is
 * decoded against.
 *
 * @param generation      the planning request the response answers
 * @param calendarDay     the planned day
 * @param nominalWake     the nominal wake the request advertised
 * @param wakeSleepOffset the villager's personal offset, added to nominal sleep times
 * @param menu            the behavior options the request advertised, by behavior key, stored as an immutable copy;
 *                        possibly empty
 */
@Builder
public record PlanningRequestCapture(
        PlanningGeneration generation,
        long calendarDay,
        TimeOfDay nominalWake,
        GameTicks wakeSleepOffset,
        Map<BehaviorKey, BehaviorOption> menu
) {

    public PlanningRequestCapture {
        Validate.notNull(generation, "PLAN request capture generation must not be null for day %d", calendarDay);
        Validate.notNull(nominalWake, "PLAN request capture nominal wake must not be null for day %d", calendarDay);
        Validate.notNull(wakeSleepOffset, "PLAN request capture offset must not be null for day %d", calendarDay);
        Validate.notNull(menu, "PLAN request capture menu must not be null for day %d", calendarDay);
        menu = Map.copyOf(menu);
    }

}
