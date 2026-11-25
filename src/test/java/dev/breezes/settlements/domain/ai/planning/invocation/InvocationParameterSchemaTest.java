package dev.breezes.settlements.domain.ai.planning.invocation;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;

class InvocationParameterSchemaTest {

    @Test
    void rejectsAnEmptyTargetTypeVocabulary() {
        // Arrange
        Set<ResourceLocation> noEntityTypes = Set.of();

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new InvocationParameterSchema(noEntityTypes));
    }

}
