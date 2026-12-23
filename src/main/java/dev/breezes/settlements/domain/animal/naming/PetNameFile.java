package dev.breezes.settlements.domain.animal.naming;

import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * The names one datapack file adds.
 *
 * @param petTypeIds the entity type ids of the kinds of pet that can be given the names
 */
public record PetNameFile(List<ResourceLocation> petTypeIds, PetNamePool names) {
}
