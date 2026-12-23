package dev.breezes.settlements.application.ui.book.pets;

import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.infrastructure.minecraft.entities.pet.PetState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VillagerListedPetStateTest {

    private static final ResourceKey<Level> HOME = dimension("home");
    private static final ResourceKey<Level> AWAY = dimension("away");
    private static final BlockPos POSITION = new BlockPos(1, 2, 3);

    @Test
    void petInTheReadersDimension_keepsItsPosition() {
        // Act
        VillagerListedPetState seen = VillagerListedPetState.seenFrom(stateIn(HOME), HOME);

        // Assert
        assertEquals(POSITION, seen.position());
    }

    @Test
    void petInAnotherDimension_losesOnlyItsPosition() {
        // Act
        VillagerListedPetState seen = VillagerListedPetState.seenFrom(stateIn(AWAY), HOME);

        // Assert
        assertNull(seen.position());
        assertEquals(TranslatableName.untranslated("Biscuit"), seen.customName());
        assertEquals(displayTag(), seen.displayTag());
    }

    @Test
    void healthShare_isExact_withinTheMaximum() {
        // Arrange: more health than the maximum is left when a pet loses a bonus to its maximum
        VillagerListedPetState hurt = VillagerListedPetState.builder().health(5).maxHealth(8).build();
        VillagerListedPetState overfull = VillagerListedPetState.builder().health(9).maxHealth(8).build();
        VillagerListedPetState withoutMaximum = VillagerListedPetState.builder().health(5).maxHealth(0).build();

        // Act and assert
        assertEquals(0.625F, hurt.healthShare());
        assertEquals(1.0F, overfull.healthShare());
        assertEquals(0.0F, withoutMaximum.healthShare());
    }

    private static CompoundTag displayTag() {
        CompoundTag displayTag = new CompoundTag();
        displayTag.putString("coat", "test:spotted");
        return displayTag;
    }

    private static PetState stateIn(ResourceKey<Level> dimension) {
        return PetState.builder()
                .displayTag(displayTag())
                .customName(TranslatableName.untranslated("Biscuit"))
                .health(5)
                .maxHealth(8)
                .dimension(dimension)
                .position(POSITION)
                .build();
    }

    private static ResourceKey<Level> dimension(String path) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("test", path));
    }

}
