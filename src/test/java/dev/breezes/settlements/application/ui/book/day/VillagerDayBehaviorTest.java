package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class VillagerDayBehaviorTest {

    private static final BehaviorKey KEY = BehaviorKey.FISHING;
    private static final String DISPLAY_NAME_KEY = "ui.settlements.behavior.fishing";
    private static final ResourceLocation ICON_ITEM_ID = ResourceLocation.parse("minecraft:fishing_rod");

    @Test
    void construction_everyFieldAtItsLimit_isAccepted() {
        // Arrange
        BehaviorKey longestKey = BehaviorKey.of("k".repeat(VillagerDayLimits.MAX_BEHAVIOR_KEY_LENGTH));

        // Act & Assert
        Assertions.assertDoesNotThrow(() -> VillagerDayBehavior.builder()
                .behaviorKey(longestKey)
                .display(VillagerDayFixtures.longestDisplay())
                .build());
    }

    @Test
    void construction_displayNameKeyPastLimit_isRejected() {
        // Arrange
        BehaviorDisplayMetadata display = display("k".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1), ICON_ITEM_ID);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> VillagerDayBehavior.builder()
                .behaviorKey(KEY)
                .display(display)
                .build());
    }

    @Test
    void construction_iconItemIdPastLimit_isRejected() {
        // Arrange
        ResourceLocation tooLong = ResourceLocation.fromNamespaceAndPath("settlements",
                "x".repeat(VillagerDayLimits.MAX_KEY_LENGTH));
        BehaviorDisplayMetadata display = display(DISPLAY_NAME_KEY, tooLong);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> VillagerDayBehavior.builder()
                .behaviorKey(KEY)
                .display(display)
                .build());
    }

    private static BehaviorDisplayMetadata display(String displayNameKey, ResourceLocation iconItemId) {
        return BehaviorDisplayMetadata.builder().displayNameKey(displayNameKey).iconItemId(iconItemId).build();
    }

}
