package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.domain.ai.execution.EndedAction;
import dev.breezes.settlements.domain.ai.execution.ExecutionEndingReason;
import dev.breezes.settlements.domain.ai.execution.ExecutionOrigin;
import dev.breezes.settlements.domain.ai.execution.ExecutionOutcome;
import dev.breezes.settlements.domain.ai.execution.VillagerDayRecord;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import dev.breezes.settlements.domain.common.TranslatableName;
import dev.breezes.settlements.domain.world.CivilDateTime;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerDaySnapshotBuilderRecordTest {

    private static final long CALENDAR_DAY = VillagerDayFixtures.DAY;
    private static final int TODAY_PLAN_SERIAL = 4;
    private static final int REPLACED_PLAN_SERIAL = 3;
    private static final Function<BehaviorKey, Optional<BehaviorDisplayMetadata>> EVERY_BEHAVIOR_DESCRIBED =
            key -> Optional.of(BehaviorDisplayMetadata.builder()
                    .displayNameKey("ui.test." + key.id())
                    .iconItemId(ResourceLocation.withDefaultNamespace("stone"))
                    .build());

    @Test
    void isBlockActionOfPlan_isTrue_forAPlannedBlockActionOfThatInstallation() {
        // Arrange
        EndedAction deed = endedAction(ExecutionOrigin.PLANNED_BLOCK_ACTION, TODAY_PLAN_SERIAL, "Own reason");

        // Act
        boolean ownBlock = VillagerDaySnapshotBuilder.isBlockActionOfPlan(deed, TODAY_PLAN_SERIAL);

        // Assert
        assertTrue(ownBlock);
    }

    @Test
    void isBlockActionOfPlan_isFalse_forAPlannedBlockActionOfAnotherInstallation() {
        // Arrange
        EndedAction deed = endedAction(ExecutionOrigin.PLANNED_BLOCK_ACTION, REPLACED_PLAN_SERIAL, "Old reason");

        // Act
        boolean ownBlock = VillagerDaySnapshotBuilder.isBlockActionOfPlan(deed, TODAY_PLAN_SERIAL);

        // Assert
        assertFalse(ownBlock);
    }

    @Test
    void isBlockActionOfPlan_isFalse_forFillerAndSituationalDeeds() {
        // Arrange
        EndedAction spareTime = endedAction(ExecutionOrigin.PLANNED_GAP_FILLING, TODAY_PLAN_SERIAL, "");
        EndedAction situational = endedAction(ExecutionOrigin.SITUATIONAL, EndedAction.NO_INSTALLATION_SERIAL, "");

        // Act
        boolean spareTimeOwn = VillagerDaySnapshotBuilder.isBlockActionOfPlan(spareTime, TODAY_PLAN_SERIAL);
        boolean situationalOwn = VillagerDaySnapshotBuilder.isBlockActionOfPlan(situational, TODAY_PLAN_SERIAL);

        // Assert
        assertFalse(spareTimeOwn);
        assertFalse(situationalOwn);
    }

    @Test
    void isBlockActionOfPlan_isFalse_whenThereIsNoPlanForToday() {
        // Arrange
        EndedAction deed = endedAction(ExecutionOrigin.PLANNED_BLOCK_ACTION, TODAY_PLAN_SERIAL, "Reason");

        // Act
        boolean ownBlock = VillagerDaySnapshotBuilder.isBlockActionOfPlan(deed,
                VillagerDaySnapshotBuilder.NO_PLAN_SERIAL);

        // Assert
        assertFalse(ownBlock);
    }

    @Test
    void record_marksOnlyTodaysPlanBlocksAsOwn_andCarriesReasonsOnlyForReplacedPlanBlockActions() {
        // Arrange
        VillagerDayRecord record = recordStartingOnTheDay();
        record.recordEndedAction(endedAction(ExecutionOrigin.PLANNED_BLOCK_ACTION, TODAY_PLAN_SERIAL, "Own reason"));
        record.recordEndedAction(endedAction(ExecutionOrigin.PLANNED_BLOCK_ACTION, REPLACED_PLAN_SERIAL, "Old reason"));
        record.recordEndedAction(endedAction(ExecutionOrigin.PLANNED_GAP_FILLING, TODAY_PLAN_SERIAL, "Spare reason"));
        record.recordEndedAction(
                endedAction(ExecutionOrigin.SITUATIONAL, EndedAction.NO_INSTALLATION_SERIAL, "Chance"));

        // Act
        VillagerDayRecordSnapshot snapshot = convert(record, TODAY_PLAN_SERIAL);

        // Assert
        List<VillagerDayDeed> deeds = deedsOf(snapshot);
        assertEquals(List.of(true, false, false, false),
                deeds.stream().map(VillagerDayDeed::belongsToTodaysPlan).toList());
        assertEquals(List.of("", "Old reason", "", ""), deeds.stream().map(VillagerDayDeed::reason).toList());
        assertEquals(TODAY_PLAN_SERIAL, snapshot.planSerial());
    }

    @Test
    void record_marksNoDeedAsOwn_andCarriesEveryBlockActionsReason_whenThereIsNoPlanForToday() {
        // Arrange
        VillagerDayRecord record = recordStartingOnTheDay();
        record.recordEndedAction(endedAction(ExecutionOrigin.PLANNED_BLOCK_ACTION, TODAY_PLAN_SERIAL, "Yesterday's"));

        // Act
        VillagerDayRecordSnapshot snapshot = convert(record, VillagerDaySnapshotBuilder.NO_PLAN_SERIAL);

        // Assert
        VillagerDayDeed deed = deedsOf(snapshot).getFirst();
        assertFalse(deed.belongsToTodaysPlan());
        assertEquals("Yesterday's", deed.reason());
        assertEquals(VillagerDaySnapshotBuilder.NO_PLAN_SERIAL, snapshot.planSerial());
    }

    @Test
    void record_keepsAppendOrder_mixingDeedsAndReplannings_andNamesEachBehaviorOnce() {
        // Arrange
        VillagerDayRecord record = recordStartingOnTheDay();
        record.recordPlanAdoption(at(100));
        // Times descend and behaviors differ, so only append order and first-occurrence indexes satisfy the assertions
        record.recordEndedAction(situationalActionEndingAt(BehaviorKey.FISHING, 450));
        record.recordPlanAdoption(at(300));
        record.recordEndedAction(situationalActionEndingAt(BehaviorKey.EAT_FOOD, 250));
        record.recordEndedAction(situationalActionEndingAt(BehaviorKey.FISHING, 400));

        // Act
        VillagerDayRecordSnapshot snapshot = convert(record, TODAY_PLAN_SERIAL);

        // Assert
        assertEquals(4, snapshot.entries().size());
        VillagerDayDeed first = assertInstanceOf(VillagerDayDeed.class, snapshot.entries().get(0));
        VillagerDayDeed third = assertInstanceOf(VillagerDayDeed.class, snapshot.entries().get(2));
        VillagerDayDeed fourth = assertInstanceOf(VillagerDayDeed.class, snapshot.entries().get(3));
        assertEquals(at(450), first.endedAt());
        assertEquals(0, first.behaviorIndex());
        assertEquals(new VillagerDayReplanning(at(300)), snapshot.entries().get(1));
        assertEquals(at(250), third.endedAt());
        assertEquals(1, third.behaviorIndex());
        assertEquals(at(400), fourth.endedAt());
        assertEquals(0, fourth.behaviorIndex());
        assertEquals(2, snapshot.behaviors().size());
        assertEquals(CALENDAR_DAY, snapshot.calendarDay());
        assertEquals(record.getCoverageStart(), snapshot.coverageStartedAt());
    }

    @Test
    void record_heldForAnotherDay_readsAsThatDaysEmptyRecordWithNoCoverageClaim() {
        // Arrange
        VillagerDayRecord record = recordStartingOnTheDay();
        record.recordEndedAction(endedAction(ExecutionOrigin.SITUATIONAL, EndedAction.NO_INSTALLATION_SERIAL, ""));
        long nextDay = CALENDAR_DAY + 1;

        // Act
        VillagerDayRecordSnapshot snapshot = VillagerDaySnapshotBuilder.recordOf(record, nextDay, TODAY_PLAN_SERIAL,
                EVERY_BEHAVIOR_DESCRIBED);

        // Assert
        assertEquals(nextDay, snapshot.calendarDay());
        assertTrue(snapshot.entries().isEmpty());
        assertTrue(snapshot.behaviors().isEmpty());
        assertNull(snapshot.coverageStartedAt());
        assertFalse(snapshot.droppedEarlierEntries());
        assertEquals(0, snapshot.firstSequence());
    }

    @Test
    void record_withDroppedEntries_reportsTheDropAndTheFirstRetainedSequence() {
        // Arrange
        VillagerDayRecord record = recordStartingOnTheDay();
        for (int i = 0; i < VillagerDayRecord.MAX_ENTRIES + 2; i++) {
            record.recordEndedAction(endedAction(ExecutionOrigin.SITUATIONAL, EndedAction.NO_INSTALLATION_SERIAL, ""));
        }

        // Act
        VillagerDayRecordSnapshot snapshot = convert(record, TODAY_PLAN_SERIAL);

        // Assert
        assertTrue(snapshot.droppedEarlierEntries());
        assertEquals(record.firstSequence(), snapshot.firstSequence());
        assertEquals(VillagerDayRecord.MAX_ENTRIES, snapshot.entries().size());
    }

    @Test
    void deed_recipient_isFittedToTheWire() {
        // Arrange
        VillagerDayRecord record = recordStartingOnTheDay();
        String overlongName = "n".repeat(VillagerDayLimits.MAX_RECIPIENT_NAME_CODE_POINTS + 50);
        EndedAction toAVillager = endedActionFor(ActionRecipient.builder()
                .entityTypeId("minecraft:villager")
                .name(TranslatableName.untranslated(overlongName))
                .build());
        EndedAction toAnUnrepresentableType = endedActionFor(ActionRecipient.builder()
                .entityTypeId("t".repeat(VillagerDayLimits.MAX_KEY_LENGTH + 1))
                .name(TranslatableName.untranslated("Bram"))
                .build());
        record.recordEndedAction(toAVillager);
        record.recordEndedAction(toAnUnrepresentableType);

        // Act
        VillagerDayRecordSnapshot snapshot = convert(record, TODAY_PLAN_SERIAL);

        // Assert
        List<VillagerDayDeed> deeds = deedsOf(snapshot);
        assertEquals("n".repeat(VillagerDayLimits.MAX_RECIPIENT_NAME_CODE_POINTS - 1) + "…",
                deeds.get(0).recipient().name().text());
        assertNull(deeds.get(1).recipient());
    }

    private static VillagerDayRecordSnapshot convert(VillagerDayRecord record, int todayPlanSerial) {
        return VillagerDaySnapshotBuilder.recordOf(record, CALENDAR_DAY, todayPlanSerial, EVERY_BEHAVIOR_DESCRIBED);
    }

    private static List<VillagerDayDeed> deedsOf(VillagerDayRecordSnapshot snapshot) {
        return snapshot.entries().stream().map(entry -> assertInstanceOf(VillagerDayDeed.class, entry)).toList();
    }

    private static VillagerDayRecord recordStartingOnTheDay() {
        VillagerDayRecord record = new VillagerDayRecord();
        record.startCoverageAt(at(50));
        return record;
    }

    private static CivilDateTime at(int civilTick) {
        return VillagerDayFixtures.at(civilTick);
    }

    private static EndedAction endedAction(ExecutionOrigin origin, int installationSerial, String reason) {
        return EndedAction.builder()
                .outcome(outcomeOf(origin))
                .reason(reason)
                .installationSerial(installationSerial)
                .build();
    }

    private static EndedAction situationalActionEndingAt(BehaviorKey behaviorKey, int endCivilTick) {
        return EndedAction.builder()
                .outcome(outcomeOf(behaviorKey, ExecutionOrigin.SITUATIONAL, endCivilTick))
                .reason("")
                .installationSerial(EndedAction.NO_INSTALLATION_SERIAL)
                .build();
    }

    private static EndedAction endedActionFor(ActionRecipient recipient) {
        return EndedAction.builder()
                .outcome(outcomeOf(ExecutionOrigin.SITUATIONAL))
                .reason("")
                .recipient(recipient)
                .installationSerial(EndedAction.NO_INSTALLATION_SERIAL)
                .build();
    }

    private static ExecutionOutcome outcomeOf(ExecutionOrigin origin) {
        return outcomeOf(origin, 250);
    }

    private static ExecutionOutcome outcomeOf(ExecutionOrigin origin, int endCivilTick) {
        return outcomeOf(BehaviorKey.FISHING, origin, endCivilTick);
    }

    private static ExecutionOutcome outcomeOf(BehaviorKey behaviorKey, ExecutionOrigin origin, int endCivilTick) {
        return ExecutionOutcome.builder()
                .behaviorKey(behaviorKey)
                .origin(origin)
                .situationalTier(origin == ExecutionOrigin.SITUATIONAL ? SituationalTier.OPPORTUNISTIC : null)
                .startedAt(at(200))
                .endedAt(at(endCivilTick))
                .endingReason(ExecutionEndingReason.COMPLETED)
                .build();
    }

}
