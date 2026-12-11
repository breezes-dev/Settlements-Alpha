package dev.breezes.settlements.application.ui.book;

import dev.breezes.settlements.domain.personality.OriginType;
import lombok.Builder;
import net.minecraft.core.BlockPos;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nullable;

/**
 * Snapshot of a villager's server-held Character facts, apart from its nature, for one viewing player, with value
 * equality.
 */
@Builder
public record VillagerLiveFactsSnapshot(
        OriginType origin,
        VillagerHungerCategory hungerCategory,
        int hungerPercent,
        int reputation,
        @Nullable BlockPos bedPos,
        @Nullable BlockPos jobSitePos,
        @Nullable BlockPos bellPos,
        int tradeExperience
) {

    public VillagerLiveFactsSnapshot {
        Validate.inclusiveBetween(0, 100, hungerPercent, "hungerPercent must be from 0 to 100, was %d", hungerPercent);
    }

}
