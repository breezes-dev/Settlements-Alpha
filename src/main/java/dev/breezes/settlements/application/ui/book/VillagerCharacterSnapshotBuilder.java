package dev.breezes.settlements.application.ui.book;

import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceGate;
import dev.breezes.settlements.application.hunger.HungerConfig;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.genetics.GeneticsProfile;
import dev.breezes.settlements.domain.personality.PersonalityStatus;
import dev.breezes.settlements.domain.personality.VillagerPersonality;
import dev.breezes.settlements.infrastructure.minecraft.attachments.VillagerOriginAttachment;
import dev.breezes.settlements.infrastructure.minecraft.attachments.VillagerPersonalityAttachment;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

@ServerSide
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class VillagerCharacterSnapshotBuilder {

    private final HungerConfig hungerConfig;
    private final InferenceGate inferenceGate;

    /**
     * Builds a snapshot of the villager's live facts, including its reputation with the given player.
     */
    public VillagerLiveFactsSnapshot buildLiveFacts(@Nonnull BaseVillager villager, @Nonnull ServerPlayer player) {
        return VillagerLiveFactsSnapshot.builder()
                .origin(VillagerOriginAttachment.read(villager))
                .hungerCategory(VillagerHungerCategory.categorize(villager.getHunger(), this.hungerConfig))
                .hungerPercent(Math.round(villager.getHunger() * 100))
                .reputation(villager.getPlayerReputation(player))
                .bedPos(readMemoryPos(villager, MemoryModuleType.HOME))
                .jobSitePos(readMemoryPos(villager, MemoryModuleType.JOB_SITE))
                .bellPos(readMemoryPos(villager, MemoryModuleType.MEETING_POINT))
                .tradeExperience(villager.getVillagerXp())
                .build();
    }

    /**
     * Builds a snapshot of the villager's persona and genes.
     */
    public VillagerNatureSnapshot buildNature(@Nonnull BaseVillager villager) {
        VillagerPersonality personality = VillagerPersonalityAttachment.read(villager);
        VillagerPersonaState personaState;
        String characterSketch = null;
        if (personality.status() == PersonalityStatus.READY) {
            personaState = VillagerPersonaState.WRITTEN;
            characterSketch = personality.characterSketch();
        } else if (this.inferenceGate.isEnabled(InferenceCapability.PERSONA)) {
            personaState = VillagerPersonaState.FORMING;
        } else {
            personaState = VillagerPersonaState.OFF;
        }

        return VillagerNatureSnapshot.builder()
                .personaState(personaState)
                .characterSketch(characterSketch)
                .geneValues(readGeneValues(villager))
                .build();
    }

    @Nullable
    private static BlockPos readMemoryPos(@Nonnull BaseVillager villager,
                                          @Nonnull MemoryModuleType<GlobalPos> memoryType) {
        return villager.getBrain()
                .getMemory(memoryType)
                .map(GlobalPos::pos)
                .orElse(null);
    }

    private static List<Double> readGeneValues(@Nonnull BaseVillager villager) {
        GeneticsProfile genetics = villager.getGenetics();
        List<Double> values = new ArrayList<>(GeneType.VALUES.length);
        for (GeneType geneType : GeneType.VALUES) {
            values.add(genetics.getGeneValue(geneType));
        }
        return values;
    }

}
