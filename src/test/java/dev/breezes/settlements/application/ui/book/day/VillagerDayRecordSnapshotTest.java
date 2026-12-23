package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

class VillagerDayRecordSnapshotTest {

    @Test
    void deed_reasonOnPlannedBlockActionFromAnotherPlan_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.deedBuilder()
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .belongsToTodaysPlan(false)
                .reason("A replaced plan's reason")
                .build());
    }

    @Test
    void deed_reasonOnDeedFromTodaysPlan_isRejected() {
        // Arrange
        VillagerDayDeed.VillagerDayDeedBuilder builder = VillagerDayFixtures.deedBuilder()
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .belongsToTodaysPlan(true)
                .reason("The plan already says why");

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void deed_reasonOnADeedThatIsNotAPlannedBlockAction_isRejected() {
        // Act & Assert
        for (ExecutionOrigin origin : List.of(ExecutionOrigin.PLANNED_GAP_FILLING, ExecutionOrigin.SITUATIONAL)) {
            Assertions.assertThrows(IllegalArgumentException.class,
                    () -> VillagerDayFixtures.deedBuilder().origin(origin).reason("Why").build(), origin.name());
        }
    }

    @Test
    void deed_belongsToTodaysPlanOnADeedThatIsNotAPlannedBlockAction_isRejected() {
        // Arrange
        VillagerDayDeed.VillagerDayDeedBuilder builder = VillagerDayFixtures.deedBuilder()
                .origin(ExecutionOrigin.PLANNED_GAP_FILLING)
                .belongsToTodaysPlan(true);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void deed_startExactlyWhenOutcomeStarted_isEnforced() {
        // Arrange
        VillagerDayDeed.VillagerDayDeedBuilder neverStartedWithStart = VillagerDayFixtures.deedBuilder()
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .outcome(VillagerDayOutcome.COULD_NOT)
                .startedAt(new CivilDateTime(1L));
        VillagerDayDeed.VillagerDayDeedBuilder startedWithoutStart = VillagerDayFixtures.deedBuilder()
                .outcome(VillagerDayOutcome.STOPPED)
                .startedAt(null);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, neverStartedWithStart::build);
        Assertions.assertThrows(IllegalArgumentException.class, startedWithoutStart::build);
    }

    @Test
    void deed_recipientOnAnActionThatNeverStarted_isRejected() {
        // Arrange
        VillagerDayDeed.VillagerDayDeedBuilder builder = VillagerDayFixtures.deedBuilder()
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .outcome(VillagerDayOutcome.NO_TIME)
                .startedAt(null)
                .recipient(VillagerDayFixtures.recipient());

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void deed_recipientTypeIdPastLimit_isRejected() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder()
                .entityTypeId("t".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1))
                .name(null)
                .build();
        VillagerDayDeed.VillagerDayDeedBuilder builder = VillagerDayFixtures.deedBuilder().recipient(recipient);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void deed_recipientNamePastLimit_isRejected() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder()
                .entityTypeId("minecraft:villager")
                .name(TranslatableName.untranslated("n".repeat(VillagerDayLimits.MAX_RECIPIENT_NAME_LENGTH + 1)))
                .build();
        VillagerDayDeed.VillagerDayDeedBuilder builder = VillagerDayFixtures.deedBuilder().recipient(recipient);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void deed_recipientWithoutNameAtTheTypeIdLimit_isAccepted() {
        // Arrange
        ActionRecipient recipient = ActionRecipient.builder()
                .entityTypeId("t".repeat(VillagerDayLimits.MAX_KEY_LENGTH))
                .name(null)
                .build();

        // Act & Assert
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.deedBuilder().recipient(recipient).build());
    }

    @Test
    void construction_deedIndexOutsideTable_isRejected() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .entries(List.of(VillagerDayFixtures.deedBuilder().behaviorIndex(1).build()))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_deedFromTodaysPlanWithZeroSerial_isRejected() {
        // Arrange
        VillagerDayDeed deedFromTodaysPlan = VillagerDayFixtures.deedBuilder()
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .belongsToTodaysPlan(true)
                .build();
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .planSerial(0)
                .entries(List.of(deedFromTodaysPlan))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void deed_neverStartedWithAnOriginOtherThanPlannedBlockAction_isRejected() {
        // Act & Assert
        for (ExecutionOrigin origin : List.of(ExecutionOrigin.PLANNED_GAP_FILLING, ExecutionOrigin.SITUATIONAL)) {
            Assertions.assertThrows(IllegalArgumentException.class, () -> VillagerDayFixtures.deedBuilder()
                    .origin(origin)
                    .outcome(VillagerDayOutcome.NO_TIME)
                    .startedAt(null)
                    .build(), origin.name());
        }
    }

    @Test
    void deed_neverStartedAsPlannedBlockAction_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.deedBuilder()
                .origin(ExecutionOrigin.PLANNED_BLOCK_ACTION)
                .outcome(VillagerDayOutcome.NO_TIME)
                .startedAt(null)
                .build());
    }

    @Test
    void deed_recipientOnAStartedDeedOfAnyOrigin_isAccepted() {
        // Act & Assert
        for (ExecutionOrigin origin : ExecutionOrigin.values()) {
            Assertions.assertDoesNotThrow(
                    () -> VillagerDayFixtures.deedBuilder()
                            .origin(origin)
                            .recipient(VillagerDayFixtures.recipient())
                            .build(),
                    origin.name());
        }
    }

    @Test
    void construction_droppedEntriesExactlyWhenFirstSequenceIsPositive_isEnforced() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder droppedFromStart =
                VillagerDayFixtures.recordBuilder()
                        .droppedEarlierEntries(true)
                        .firstSequence(0);
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder droppedUnflagged =
                VillagerDayFixtures.recordBuilder()
                        .entries(List.of(replanning()))
                        .droppedEarlierEntries(false)
                        .firstSequence(3);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, droppedFromStart::build);
        Assertions.assertThrows(IllegalArgumentException.class, droppedUnflagged::build);
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.recordBuilder()
                .entries(List.of(replanning()))
                .droppedEarlierEntries(true)
                .firstSequence(3)
                .build());
    }

    @Test
    void construction_noEntriesWithPositiveFirstSequence_isRejected() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .droppedEarlierEntries(true)
                .firstSequence(3);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_coverageStartOnAnotherDay_isRejected() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .coverageStartedAt(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY - 1, 5_000));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_deedEndOnAnotherDay_isRejected() {
        // Arrange
        VillagerDayDeed deed = VillagerDayFixtures.deedBuilder()
                .endedAt(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY + 1, 100))
                .build();
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .entries(List.of(deed))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_replanningOnAnotherDay_isRejected() {
        // Arrange
        VillagerDayReplanning replanningOnAnotherDay = new VillagerDayReplanning(
                VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY - 1, 100));
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .entries(List.of(replanningOnAnotherDay));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_deedThatStartedBeforeTheRecordsDay_isAccepted() {
        // Arrange
        VillagerDayDeed deed = VillagerDayFixtures.deedBuilder()
                .startedAt(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY - 1, 20_000))
                .build();
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .entries(List.of(deed))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));

        // Act & Assert
        Assertions.assertDoesNotThrow(builder::build);
    }

    @Test
    void construction_repeatedBehaviorKey_isRejected() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .behaviors(List.of(VillagerDayFixtures.behaviorWithKeyAndLabel("fishing", "angling"),
                        VillagerDayFixtures.behaviorWithKeyAndLabel("fishing", "casting")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_lastEntrySequenceBeyondIntRange_isRejected() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .entries(List.of(replanning(), replanning()))
                .droppedEarlierEntries(true)
                .firstSequence(Integer.MAX_VALUE);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_lastEntrySequenceExactlyAtIntMaximum_isAccepted() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .entries(List.of(replanning(), replanning()))
                .droppedEarlierEntries(true)
                .firstSequence(Integer.MAX_VALUE - 1);

        // Act & Assert
        Assertions.assertDoesNotThrow(builder::build);
    }

    @Test
    void construction_entriesPastCap_areRejected() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .entries(Collections.nCopies(VillagerDayLimits.MAX_RECORD_ENTRIES + 1, replanning()));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_behaviorsPastCap_areRejected() {
        // Arrange
        VillagerDayRecordSnapshot.VillagerDayRecordSnapshotBuilder builder = VillagerDayFixtures.recordBuilder()
                .behaviors(VillagerDayFixtures.distinctBehaviors(VillagerDayLimits.MAX_RECORD_BEHAVIORS + 1));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    private static VillagerDayReplanning replanning() {
        return new VillagerDayReplanning(VillagerDayFixtures.at(9_000));
    }

}
