package dev.breezes.settlements.application.ui.book.day;

import org.apache.commons.lang3.Validate;

/**
 * A behavior or break that can fill a block's spare time.
 *
 * @param isBreak       whether the entry is a break
 * @param behaviorIndex nonnegative index into the plan's behavior table, or {@link #NO_BEHAVIOR_INDEX} for a break
 */
public record VillagerDayFillerEntry(boolean isBreak, int behaviorIndex) {

    // Keep the break index outside every table so an accidental lookup fails
    public static final int NO_BEHAVIOR_INDEX = -1;

    public VillagerDayFillerEntry {
        Validate.isTrue(isBreak ? behaviorIndex == NO_BEHAVIOR_INDEX : behaviorIndex >= 0,
                "Day filler entry must have behavior index %d exactly when it is a break, not %d",
                NO_BEHAVIOR_INDEX, behaviorIndex);
    }

    public static VillagerDayFillerEntry ofBehavior(int behaviorIndex) {
        return new VillagerDayFillerEntry(false, behaviorIndex);
    }

    public static VillagerDayFillerEntry ofBreak() {
        return new VillagerDayFillerEntry(true, NO_BEHAVIOR_INDEX);
    }

}
