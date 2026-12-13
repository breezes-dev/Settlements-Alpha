package dev.breezes.settlements.application.ui.book.goods;

import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A villager requirement that any one of its choices can satisfy. The choices list is unmodifiable.
 *
 * @param choices   one or more item or tag matches with no null elements
 * @param shortfall how many more the villager needs, at least 1, or null when unknown
 */
@Builder
public record VillagerNeed(List<ItemMatch> choices, @Nullable Integer shortfall) {

    /**
     * @throws IllegalArgumentException if choices is empty or shortfall is present and less than 1
     * @throws NullPointerException     if choices or any of its elements is null
     */
    public VillagerNeed {
        choices = List.copyOf(choices);
        Validate.isTrue(!choices.isEmpty(), "choices must not be empty");
        // Guard against unboxing a missing shortfall in the check or its message arguments
        if (shortfall != null) {
            Validate.isTrue(shortfall >= 1, "shortfall must be at least 1: %s", shortfall);
        }
    }

}
