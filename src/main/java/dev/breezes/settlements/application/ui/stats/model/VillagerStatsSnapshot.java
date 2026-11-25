package dev.breezes.settlements.application.ui.stats.model;

import dev.breezes.settlements.application.ui.shared.model.SchedulePhase;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.personality.OriginType;
import lombok.Builder;
import net.minecraft.core.BlockPos;

import javax.annotation.Nullable;

@Builder
public record VillagerStatsSnapshot(
        long gameTime,
        int villagerEntityId,
        @Nullable String villagerName,
        String professionKey,
        int expertiseLevel,
        float currentHealth,
        float maxHealth,
        double[] geneValues,
        @Nullable BlockPos homePos,
        @Nullable BlockPos workstationPos,
        @Nullable String activeBehaviorNameKey,
        @Nullable String activeBehaviorIconId,
        SchedulePhase schedulePhase,
        int reputation,
        float hunger,
        int walletBalance,
        @Nullable String characterSketch,
        @Nullable OriginType origin
) {

    public VillagerStatsSnapshot {
        if (geneValues.length != GeneType.VALUES.length) {
            throw new IllegalArgumentException("geneValues must have exactly " + GeneType.VALUES.length + " entries");
        }
        geneValues = geneValues.clone();
    }

    @Override
    public double[] geneValues() {
        return geneValues.clone();
    }

}
