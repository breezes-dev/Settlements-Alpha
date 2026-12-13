package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.domain.ai.planning.AgendaGapFillingMode;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

class VillagerDayPlanSnapshotTest {

    private static final VillagerDayPlan INSTALLED_PLAN = VillagerDayFixtures.fullPlan();
    private static final VillagerDayPlan UNINSTALLED_PLAN = VillagerDayFixtures.planBuilder()
            .installedAt(null)
            .build();

    @Test
    void construction_todayPlanWithSerialAndInstallation_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> snapshot(VillagerDayPlanDay.TODAY, 4, INSTALLED_PLAN));
    }

    @Test
    void construction_tomorrowPlanWithoutSerialOrInstallation_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> snapshot(VillagerDayPlanDay.TOMORROW, 0, UNINSTALLED_PLAN));
    }

    @Test
    void construction_noPlanWithoutSerial_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> snapshot(VillagerDayPlanDay.TODAY, 0, null));
        Assertions.assertDoesNotThrow(() -> snapshot(VillagerDayPlanDay.TOMORROW, 0, null));
    }

    @Test
    void construction_todayPlanWithoutSerial_isRejected() {
        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> snapshot(VillagerDayPlanDay.TODAY, 0, INSTALLED_PLAN));
    }

    @Test
    void construction_serialWithoutTodayPlan_isRejected() {
        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> snapshot(VillagerDayPlanDay.TODAY, 1, null));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> snapshot(VillagerDayPlanDay.TOMORROW, 1, UNINSTALLED_PLAN));
        Assertions.assertThrows(IllegalArgumentException.class, () -> snapshot(VillagerDayPlanDay.TODAY, -1, null));
    }

    @Test
    void construction_todayPlanWithoutInstallation_isRejected() {
        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> snapshot(VillagerDayPlanDay.TODAY, 4, UNINSTALLED_PLAN));
    }

    @Test
    void construction_tomorrowPlanWithInstallation_isRejected() {
        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> snapshot(VillagerDayPlanDay.TOMORROW, 0, INSTALLED_PLAN));
    }

    @Test
    void planConstruction_actionIndexOutsideTable_isRejected() {
        // Arrange
        VillagerDayPlanBlock block = VillagerDayPlanBlock.builder()
                .anchor(VillagerDayFixtures.at(7_000))
                .action(VillagerDayIntendedBehavior.builder().behaviorIndex(1).reason("").build())
                .filler(VillagerDayFiller.ambientOnly())
                .build();
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder()
                .blocks(List.of(block))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void planConstruction_fillerAndChanceIndexesOutsideTable_areRejected() {
        // Arrange
        VillagerDayPlanBlock fillerBlock = VillagerDayPlanBlock.builder()
                .anchor(VillagerDayFixtures.at(7_000))
                .filler(new VillagerDayFiller(AgendaGapFillingMode.REPEAT_SEQUENCE,
                        List.of(VillagerDayFillerEntry.ofBehavior(1))))
                .build();
        VillagerDayPlan.VillagerDayPlanBuilder fillerBuilder = VillagerDayFixtures.planBuilder()
                .blocks(List.of(fillerBlock))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));
        VillagerDayPlan.VillagerDayPlanBuilder chanceBuilder = VillagerDayFixtures.planBuilder()
                .chances(List.of(VillagerDayIntendedBehavior.builder().behaviorIndex(1).reason("").build()))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, fillerBuilder::build);
        Assertions.assertThrows(IllegalArgumentException.class, chanceBuilder::build);
    }

    @Test
    void fillerConstruction_entriesExactlyWhenNotAmbient_isEnforced() {
        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> new VillagerDayFiller(AgendaGapFillingMode.AMBIENT,
                        List.of(VillagerDayFillerEntry.ofBreak())));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> new VillagerDayFiller(AgendaGapFillingMode.WEIGHTED_RANDOM, List.of()));
    }

    @Test
    void fillerEntryConstruction_breakWithBehaviorIndex_isRejected() {
        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, () -> new VillagerDayFillerEntry(true, 2));
    }

    @Test
    void planConstruction_noAuthor_isRejected() {
        // Arrange
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder().author(null);

        // Act & Assert
        Assertions.assertThrows(NullPointerException.class, builder::build);
    }

    @Test
    void planConstruction_wakeNotBeforeBedtime_isRejected() {
        // Arrange
        VillagerDayPlan.VillagerDayPlanBuilder equal = VillagerDayFixtures.planBuilder()
                .wake(VillagerDayFixtures.at(6_000))
                .bedtime(VillagerDayFixtures.at(6_000));
        VillagerDayPlan.VillagerDayPlanBuilder after = VillagerDayFixtures.planBuilder()
                .wake(VillagerDayFixtures.at(7_000))
                .bedtime(VillagerDayFixtures.at(6_000));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, equal::build);
        Assertions.assertThrows(IllegalArgumentException.class, after::build);
    }

    @Test
    void planConstruction_anchorsNotStrictlyIncreasing_areRejected() {
        // Arrange
        VillagerDayPlan.VillagerDayPlanBuilder repeated = VillagerDayFixtures.planBuilder()
                .blocks(List.of(blockAt(7_000), blockAt(7_000)));
        VillagerDayPlan.VillagerDayPlanBuilder decreasing = VillagerDayFixtures.planBuilder()
                .blocks(List.of(blockAt(8_000), blockAt(7_000)));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, repeated::build);
        Assertions.assertThrows(IllegalArgumentException.class, decreasing::build);
    }

    @Test
    void planConstruction_anchorBeforeWake_isAccepted() {
        // Arrange
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder()
                .wake(VillagerDayFixtures.at(6_000))
                .blocks(List.of(blockAt(5_000)));

        // Act & Assert
        Assertions.assertDoesNotThrow(builder::build);
    }

    @Test
    void planConstruction_wakeBedtimeOrAnchorOnAnotherDay_isRejected() {
        // Arrange
        CivilDateTime nextDay = VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY + 1, 7_000);
        VillagerDayPlan.VillagerDayPlanBuilder wake = VillagerDayFixtures.planBuilder()
                .wake(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY - 1, 20_000));
        VillagerDayPlan.VillagerDayPlanBuilder bedtime = VillagerDayFixtures.planBuilder()
                .bedtime(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY + 1, 20_000));
        VillagerDayPlanBlock otherDayBlock = VillagerDayPlanBlock.builder()
                .anchor(nextDay)
                .filler(VillagerDayFiller.ambientOnly())
                .build();
        VillagerDayPlan.VillagerDayPlanBuilder anchor = VillagerDayFixtures.planBuilder()
                .blocks(List.of(otherDayBlock));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, wake::build);
        Assertions.assertThrows(IllegalArgumentException.class, bedtime::build);
        Assertions.assertThrows(IllegalArgumentException.class, anchor::build);
    }

    @Test
    void planConstruction_installationOnAnotherDay_isAccepted() {
        // Arrange
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder()
                .installedAt(VillagerDayFixtures.atCivilTickOnDay(VillagerDayFixtures.DAY + 1, 100));

        // Act & Assert
        Assertions.assertDoesNotThrow(builder::build);
    }

    @Test
    void planConstruction_repeatedBehaviorKey_isRejected() {
        // Arrange
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder()
                .behaviors(List.of(VillagerDayFixtures.behaviorWithKeyAndLabel("fishing", "angling"),
                        VillagerDayFixtures.behaviorWithKeyAndLabel("fishing", "casting")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void planConstruction_blocksPastCap_areRejected() {
        // Arrange
        List<VillagerDayPlanBlock> blocks = new ArrayList<>();
        for (int i = 0; i <= VillagerDayLimits.MAX_BLOCKS; i++) {
            blocks.add(blockAt(100 + i));
        }
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder().blocks(blocks);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void planConstruction_chancesPastCap_areRejected() {
        // Arrange
        VillagerDayIntendedBehavior chance = VillagerDayIntendedBehavior.builder()
                .behaviorIndex(0)
                .reason("")
                .build();
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder()
                .chances(Collections.nCopies(VillagerDayLimits.MAX_CHANCES + 1, chance))
                .behaviors(List.of(VillagerDayFixtures.behavior("fishing")));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void planConstruction_behaviorsPastCap_areRejected() {
        // Arrange
        VillagerDayPlan.VillagerDayPlanBuilder builder = VillagerDayFixtures.planBuilder()
                .behaviors(VillagerDayFixtures.distinctBehaviors(VillagerDayLimits.MAX_PLAN_BEHAVIORS + 1));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void fillerConstruction_entriesPastCap_areRejected() {
        // Arrange
        List<VillagerDayFillerEntry> entries = Collections.nCopies(
                VillagerDayLimits.MAX_FILLER_ENTRIES + 1, VillagerDayFillerEntry.ofBreak());

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> new VillagerDayFiller(AgendaGapFillingMode.WEIGHTED_RANDOM, entries));
    }

    private static VillagerDayPlanBlock blockAt(int civilTick) {
        return VillagerDayPlanBlock.builder()
                .anchor(VillagerDayFixtures.at(civilTick))
                .filler(VillagerDayFiller.ambientOnly())
                .build();
    }

    private static VillagerDayPlanSnapshot snapshot(VillagerDayPlanDay day, int serial, VillagerDayPlan plan) {
        return VillagerDayPlanSnapshot.builder().day(day).planSerial(serial).plan(plan).build();
    }

}
