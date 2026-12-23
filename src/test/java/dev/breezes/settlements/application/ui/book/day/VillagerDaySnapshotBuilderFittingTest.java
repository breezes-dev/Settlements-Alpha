package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.common.TranslatableName;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerDaySnapshotBuilderFittingTest {

    private static final int NAME_LIMIT = VillagerDayLimits.MAX_RECIPIENT_NAME_CODE_POINTS;
    private static final String SUPPLEMENTARY_CHARACTER = "😀";

    @Test
    void fitName_leavesANameBelowTheLimitUnchanged() {
        // Arrange
        String name = "a".repeat(NAME_LIMIT - 1);

        // Act
        String fitted = VillagerDaySnapshotBuilder.fitName(name);

        // Assert
        assertEquals(name, fitted);
    }

    @Test
    void fitName_leavesANameAtTheLimitUnchanged() {
        // Arrange
        String name = "a".repeat(NAME_LIMIT);

        // Act
        String fitted = VillagerDaySnapshotBuilder.fitName(name);

        // Assert
        assertEquals(name, fitted);
    }

    @Test
    void fitName_shortensANamePastTheLimitToTheLimitWithAnEllipsisLast() {
        // Arrange
        String name = "a".repeat(NAME_LIMIT + 1);

        // Act
        String fitted = VillagerDaySnapshotBuilder.fitName(name);

        // Assert
        assertEquals("a".repeat(NAME_LIMIT - 1) + "…", fitted);
        assertEquals(NAME_LIMIT, fitted.codePointCount(0, fitted.length()));
    }

    @Test
    void fitName_keepsAWholeSupplementaryCharacterThatEndsJustBeforeTheEllipsis() {
        // Arrange
        String name = "a".repeat(NAME_LIMIT - 2) + SUPPLEMENTARY_CHARACTER + "tail";

        // Act
        String fitted = VillagerDaySnapshotBuilder.fitName(name);

        // Assert
        assertEquals("a".repeat(NAME_LIMIT - 2) + SUPPLEMENTARY_CHARACTER + "…", fitted);
        assertEquals(NAME_LIMIT, fitted.codePointCount(0, fitted.length()));
    }

    @Test
    void fitName_dropsAWholeSupplementaryCharacterThatStartsAtTheCut_neverSplittingItsPair() {
        // Arrange
        String name = "a".repeat(NAME_LIMIT - 1) + SUPPLEMENTARY_CHARACTER + "tail";

        // Act
        String fitted = VillagerDaySnapshotBuilder.fitName(name);

        // Assert
        assertEquals("a".repeat(NAME_LIMIT - 1) + "…", fitted);
        assertTrue(fitted.codePoints().noneMatch(codePoint -> Character.isSurrogate((char) codePoint)));
    }

    @Test
    void fitName_ofANameOfOnlySupplementaryCharacters_countsCodePointsNotChars() {
        // Arrange
        String atTheLimit = SUPPLEMENTARY_CHARACTER.repeat(NAME_LIMIT);
        String pastTheLimit = SUPPLEMENTARY_CHARACTER.repeat(NAME_LIMIT + 1);

        // Act
        String fittedAtTheLimit = VillagerDaySnapshotBuilder.fitName(atTheLimit);
        String fittedPastTheLimit = VillagerDaySnapshotBuilder.fitName(pastTheLimit);

        // Assert
        assertEquals(atTheLimit, fittedAtTheLimit);
        assertEquals(SUPPLEMENTARY_CHARACTER.repeat(NAME_LIMIT - 1) + "…", fittedPastTheLimit);
    }

    @Test
    void fitRecipient_shortensItsNameText_andKeepsItsTranslationKeyAndEntityType() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder()
                .entityTypeId("minecraft:villager")
                .name(TranslatableName.builder()
                        .text("a".repeat(NAME_LIMIT + 10))
                        .translationKey("test.name")
                        .build())
                .build();

        // Act
        ActionRecipient fitted = VillagerDaySnapshotBuilder.fitRecipient(recipient);

        // Assert
        assertEquals("minecraft:villager", fitted.entityTypeId());
        assertEquals("a".repeat(NAME_LIMIT - 1) + "…", fitted.name().text());
        assertEquals("test.name", fitted.name().translationKey());
    }

    @Test
    void fitRecipient_leavesARecipientWithoutANameUnchanged() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder().entityTypeId("minecraft:cow").build();

        // Act
        ActionRecipient fitted = VillagerDaySnapshotBuilder.fitRecipient(recipient);

        // Assert
        assertSame(recipient, fitted);
    }

    @Test
    void fitRecipient_leavesOutARecipientWhoseEntityTypeIdIsPastTheLimit() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder()
                .entityTypeId("t".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1))
                .name(TranslatableName.untranslated("Bram"))
                .build();

        // Act
        ActionRecipient fitted = VillagerDaySnapshotBuilder.fitRecipient(recipient);

        // Assert
        assertNull(fitted);
    }

    @Test
    void fitRecipient_ofNoRecipient_isNoRecipient() {
        // Act
        ActionRecipient fitted = VillagerDaySnapshotBuilder.fitRecipient(null);

        // Assert
        assertNull(fitted);
    }

    @Test
    void fitDisplay_leavesDisplayInformationWithinTheLimitsUnchanged_andReplacesOneBeyondThem() {
        // Arrange
        BehaviorDisplayMetadata within = BehaviorDisplayMetadata.builder()
                .displayNameKey("k".repeat(VillagerDayLimits.MAX_KEY_LENGTH))
                .iconItemId(ResourceLocation.withDefaultNamespace("stone"))
                .build();
        BehaviorDisplayMetadata beyond = BehaviorDisplayMetadata.builder()
                .displayNameKey("k".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1))
                .iconItemId(ResourceLocation.withDefaultNamespace("stone"))
                .build();

        // Act
        BehaviorDisplayMetadata fittedWithin = VillagerDayBehaviorTable.fitDisplay(within);
        BehaviorDisplayMetadata fittedBeyond = VillagerDayBehaviorTable.fitDisplay(beyond);

        // Assert
        assertSame(within, fittedWithin);
        assertEquals(VillagerDayBehaviorTable.UNKNOWN_BEHAVIOR_DISPLAY, fittedBeyond);
    }

}
