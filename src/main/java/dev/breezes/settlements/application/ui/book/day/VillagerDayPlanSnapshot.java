package dev.breezes.settlements.application.ui.book.day;

import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * One day's plan, or its absence. Today's plan requires an installation time and tomorrow's omits it.
 *
 * @param planSerial the positive installation serial for today's plan, or zero for tomorrow or an absent plan
 * @param plan       the plan, or null when there is no plan for the day
 */
@Builder
public record VillagerDayPlanSnapshot(VillagerDayPlanDay day, int planSerial, @Nullable VillagerDayPlan plan) {

    public VillagerDayPlanSnapshot {
        Validate.notNull(day, "Day plan snapshot day must not be null");
        boolean todaysPlan = day == VillagerDayPlanDay.TODAY && plan != null;
        Validate.isTrue((planSerial > 0) == todaysPlan,
                "Day plan snapshot serial must be positive exactly for a plan for today, not serial %d for %s %s",
                planSerial, day, plan == null ? "without a plan" : "with a plan");
        Validate.isTrue(planSerial >= 0, "Day plan snapshot serial must not be negative");
        Validate.isTrue(plan == null || (plan.installedAt() != null) == (day == VillagerDayPlanDay.TODAY),
                "Day plan snapshot plan must have an installation time exactly when it is for today");
    }

}
