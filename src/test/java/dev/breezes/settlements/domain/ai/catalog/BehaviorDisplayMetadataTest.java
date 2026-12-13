package dev.breezes.settlements.domain.ai.catalog;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BehaviorDisplayMetadataTest {

    private static final String DISPLAY_NAME_KEY = "ui.settlements.behavior.fishing";
    private static final ResourceLocation ICON_ITEM_ID = ResourceLocation.parse("minecraft:fishing_rod");

    @Test
    void construction_nonblankKeyAndIcon_isAccepted() {
        // Act, Assert
        assertDoesNotThrow(() -> BehaviorDisplayMetadata.builder()
                .displayNameKey(DISPLAY_NAME_KEY)
                .iconItemId(ICON_ITEM_ID)
                .build());
    }

    @Test
    void construction_blankDisplayNameKey_isRejected() {
        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> BehaviorDisplayMetadata.builder()
                .displayNameKey(" ")
                .iconItemId(ICON_ITEM_ID)
                .build());
        assertThrows(IllegalArgumentException.class, () -> BehaviorDisplayMetadata.builder()
                .displayNameKey("")
                .iconItemId(ICON_ITEM_ID)
                .build());
    }

    @Test
    void construction_nullDisplayNameKey_isRejected() {
        // Act, Assert
        assertThrows(NullPointerException.class, () -> BehaviorDisplayMetadata.builder()
                .displayNameKey(null)
                .iconItemId(ICON_ITEM_ID)
                .build());
    }

    @Test
    void construction_nullIconItemId_isRejected() {
        // Act, Assert
        assertThrows(NullPointerException.class, () -> BehaviorDisplayMetadata.builder()
                .displayNameKey(DISPLAY_NAME_KEY)
                .iconItemId(null)
                .build());
    }

}
