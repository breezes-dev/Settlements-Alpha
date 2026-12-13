package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * A snapshot's behavior table. Each behavior key has a unique index, and all displays fit the wire limits.
 */
@AllArgsConstructor(access = AccessLevel.PACKAGE)
final class VillagerDayBehaviorTable {

    static final BehaviorDisplayMetadata UNKNOWN_BEHAVIOR_DISPLAY = BehaviorDisplayMetadata.builder()
            .displayNameKey("ui.settlements.book.day.unknown_behavior")
            .iconItemId(ResourceLocation.withDefaultNamespace("paper"))
            .build();

    private final Function<BehaviorKey, Optional<BehaviorDisplayMetadata>> displayLookup;
    private final Map<BehaviorKey, Integer> indexByKey = new HashMap<>();
    private final List<VillagerDayBehavior> behaviors = new ArrayList<>();

    /**
     * Returns the display information unchanged when it fits the wire limits, otherwise the unknown-behavior display.
     */
    static BehaviorDisplayMetadata fitDisplay(BehaviorDisplayMetadata display) {
        boolean fits = display.displayNameKey().length() <= VillagerDayLimits.MAX_KEY_LENGTH
                && display.iconItemId().toString().length() <= VillagerDayLimits.MAX_KEY_LENGTH;
        return fits ? display : UNKNOWN_BEHAVIOR_DISPLAY;
    }

    /**
     * Returns the index of the key's behavior, adding an entry when the key is new. A key with no display
     * information, or with an over-limit display, takes the unknown-behavior display.
     */
    int getOrAddBehaviorIndex(BehaviorKey key) {
        Integer existingIndex = this.indexByKey.get(key);
        if (existingIndex != null) {
            return existingIndex;
        }

        BehaviorDisplayMetadata display = this.displayLookup.apply(key)
                .map(VillagerDayBehaviorTable::fitDisplay)
                .orElse(UNKNOWN_BEHAVIOR_DISPLAY);
        int index = this.behaviors.size();
        this.behaviors.add(VillagerDayBehavior.builder().behaviorKey(key).display(display).build());
        this.indexByKey.put(key, index);
        return index;
    }

    /**
     * An immutable copy of the behaviors named so far, in the order they were first named.
     */
    List<VillagerDayBehavior> behaviors() {
        return List.copyOf(this.behaviors);
    }

}
