package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.common.TranslatableName;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class VillagerDayNowRunTest {

    @Test
    void construction_noOriginWithAReason_isRejected() {
        // Arrange
        VillagerDayNowRun.VillagerDayNowRunBuilder builder = runBuilder().origin(null).reason("Why");

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_noOriginWithoutAReason_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> runBuilder().origin(null).reason("").build());
    }

    @Test
    void construction_noOriginWithARecipient_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(
                () -> runBuilder().origin(null).reason("").recipient(VillagerDayFixtures.recipient()).build());
    }

    @Test
    void construction_originWithAReason_isAccepted() {
        // Act & Assert
        for (ExecutionOrigin origin : ExecutionOrigin.values()) {
            Assertions.assertDoesNotThrow(() -> runBuilder().origin(origin).reason("Why").build(), origin.name());
        }
    }

    @Test
    void construction_reasonPastLimit_isRejected() {
        // Arrange
        VillagerDayNowRun.VillagerDayNowRunBuilder builder =
                runBuilder().reason("r".repeat(VillagerDayLimits.MAX_REASON_LENGTH + 1));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_displayNameKeyPastLimit_isRejected() {
        // Arrange
        BehaviorDisplayMetadata display = BehaviorDisplayMetadata.builder()
                .displayNameKey("k".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1))
                .iconItemId(ResourceLocation.parse("minecraft:fishing_rod"))
                .build();

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> runBuilder().display(display).build());
    }

    @Test
    void construction_iconItemIdPastLimit_isRejected() {
        // Arrange
        BehaviorDisplayMetadata display = BehaviorDisplayMetadata.builder()
                .displayNameKey("ui.settlements.behavior.fishing")
                .iconItemId(ResourceLocation.fromNamespaceAndPath("settlements",
                        "x".repeat(VillagerDayLimits.MAX_KEY_LENGTH)))
                .build();

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> runBuilder().display(display).build());
    }

    @Test
    void construction_recipientTypeIdPastLimit_isRejected() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder()
                .entityTypeId("t".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1))
                .name(null)
                .build();

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> runBuilder().recipient(recipient).build());
    }

    @Test
    void construction_recipientNamePastLimit_isRejected() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder()
                .entityTypeId("minecraft:villager")
                .name(TranslatableName.untranslated("n".repeat(VillagerDayLimits.MAX_RECIPIENT_NAME_LENGTH + 1)))
                .build();

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> runBuilder().recipient(recipient).build());
    }

    private static VillagerDayNowRun.VillagerDayNowRunBuilder runBuilder() {
        return VillagerDayNowRun.builder()
                .display(BehaviorDisplayMetadata.builder()
                        .displayNameKey("ui.settlements.behavior.fishing")
                        .iconItemId(ResourceLocation.parse("minecraft:fishing_rod"))
                        .build())
                .startedAt(VillagerDayFixtures.at(7_000))
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .recipient(null)
                .reason("");
    }

}
