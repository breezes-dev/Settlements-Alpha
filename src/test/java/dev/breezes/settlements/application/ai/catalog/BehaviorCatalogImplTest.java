package dev.breezes.settlements.application.ai.catalog;

import dev.breezes.settlements.di.catalog.BehaviorCatalogEntry;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.planning.invocation.AmbientInvocation;
import dev.breezes.settlements.domain.time.GameTicks;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BehaviorCatalogImplTest {

    @Test
    void rejectsBehaviorRegisteredUnderTheAmbientId() {
        // Arrange
        Set<BehaviorCatalogEntry> entries = Set.of(entry(BehaviorKey.FISHING), entry(BehaviorKey.of(AmbientInvocation.ID)));

        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new BehaviorCatalogImpl(entries));
    }

    @Test
    void registersBehaviorsWhoseKeysAreNotReserved() {
        // Arrange
        Set<BehaviorCatalogEntry> entries = Set.of(entry(BehaviorKey.FISHING));

        // Act
        BehaviorCatalogImpl catalog = new BehaviorCatalogImpl(entries);

        // Assert
        assertTrue(catalog.exists(BehaviorKey.FISHING));
    }

    private static BehaviorCatalogEntry entry(BehaviorKey key) {
        BehaviorPlanningMetadata descriptor = BehaviorPlanningMetadata.builder()
                .key(key)
                .displayName("Test")
                .description("Test descriptor")
                .estimatedDuration(GameTicks.minutes(1))
                .preconditionSummary("test")
                .build();
        return BehaviorCatalogEntry.builder()
                .descriptor(descriptor)
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(key.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("stick"))
                        .build())
                .factory(request -> {
                    throw new UnsupportedOperationException("Behaviors are not created in this test");
                })
                .build();
    }

}
