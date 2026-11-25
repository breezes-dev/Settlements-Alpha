package dev.breezes.settlements.application.ai.planning;

import dev.breezes.settlements.application.ai.planning.HeuristicAgendaLayout.BlockWindow;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.WeightedBehavior;
import dev.breezes.settlements.domain.ai.planning.Chronotype;
import dev.breezes.settlements.domain.ai.planning.DaySleepSchedule;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import lombok.AccessLevel;
import lombok.Getter;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Schedules a villager's eligible meals, with personal timing for fixed meals and breakfast on the first usable block.
 */
final class HeuristicMealSchedule {

    static final TimeOfDay NOMINAL_LUNCH = TimeOfDay.AT_12_00;
    static final TimeOfDay NOMINAL_DINNER = TimeOfDay.AT_16_30;
    static final int MIN_TICKS_BETWEEN_MEALS = GameTicks.minutes(30).getTicksAsInt();

    private static final List<TimeOfDay> FIXED_MEAL_TIMES = List.of(NOMINAL_LUNCH, NOMINAL_DINNER);

    @Nullable
    private final WeightedBehavior mealOption;
    @Getter(AccessLevel.PACKAGE)
    private final List<Integer> fixedAnchors;

    HeuristicMealSchedule(List<WeightedBehavior> menuAgendaOptions, DaySleepSchedule sleepSchedule, Chronotype chronotype) {
        this.mealOption = menuAgendaOptions.stream().filter(option -> reserves(option.key())).findFirst().orElse(null);
        if (this.mealOption == null) {
            this.fixedAnchors = List.of();
            return;
        }

        int nominalWake = sleepSchedule.nominalWake().getCivilTick();
        // The villager sleeps through a meal at or after the exact bedtime, and a fixed anchor shapes the neighboring
        // blocks even when it has no waking time of its own.
        int latestEnd = Math.min(sleepSchedule.nominalBedtime().getCivilTick(), sleepSchedule.bedtime().civilTick());
        this.fixedAnchors = FIXED_MEAL_TIMES.stream()
                .map(time -> time.getCivilTick() + chronotype.mealOffsetTicks())
                .filter(anchor -> anchor >= nominalWake && anchor < latestEnd)
                .toList();
    }

    /**
     * Returns whether this key is reserved for meals within the heuristic agenda.
     */
    static boolean reserves(BehaviorKey key) {
        return key.equals(BehaviorKey.EAT_FOOD);
    }

    boolean hasMealOption() {
        return this.mealOption != null;
    }

    /**
     * Assigns meals to the fixed anchors that have usable windows, and breakfast to the first usable window when the
     * first fixed meal comes at least {@link #MIN_TICKS_BETWEEN_MEALS} after that window's usable start. Assignments are
     * keyed by their nominal anchors.
     */
    Map<Integer, WeightedBehavior> assignActions(List<BlockWindow> windows) {
        if (this.mealOption == null || windows.isEmpty()) {
            return Map.of();
        }

        Map<Integer, WeightedBehavior> actions = new HashMap<>();
        Integer firstFixedMeal = null;
        for (BlockWindow window : windows) {
            int anchor = window.anchorTick();
            if (this.fixedAnchors.contains(anchor)) {
                if (firstFixedMeal == null) {
                    firstFixedMeal = anchor;
                }
                actions.put(anchor, this.mealOption);
            }
        }

        BlockWindow first = windows.getFirst();
        // Late wake can leave less room before the next meal than the nominal anchors suggest.
        if (firstFixedMeal == null || firstFixedMeal - first.usableStartTick() >= MIN_TICKS_BETWEEN_MEALS) {
            actions.put(first.anchorTick(), this.mealOption);
        }
        return actions;
    }

}
