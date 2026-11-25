package dev.breezes.settlements.application.ai.inference.persona;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.genetics.GeneSignal;
import dev.breezes.settlements.infrastructure.minecraft.attachments.VillagerOriginAttachment;
import dev.breezes.settlements.infrastructure.minecraft.attachments.VillagerPersonaLineageAttachment;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import javax.annotation.Nonnull;

/**
 * Converts live villager state into a {@link PersonaVillagerRequest} for SIS.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class PersonaRequestAssembler {

    public PersonaVillagerRequest assemble(@Nonnull BaseVillager villager) {
        return PersonaVillagerRequest.fromDomain(
                villager.getUUID(),
                VillagerOriginAttachment.read(villager),
                VillagerProfessionKey.NITWIT.equals(villager.getProfession()),
                GeneSignal.allFrom(villager.getGenetics()),
                VillagerPersonaLineageAttachment.read(villager));
    }

}
