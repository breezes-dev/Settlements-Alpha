package dev.breezes.settlements.application.ui.book.goods;

import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerGoodsPublishStateTest {

    private static final long FIRST_CHECK_GAME_TIME = 1_000L;
    private static final int PURSE = 12;
    private static final int BACKPACK_VERSION = 5;
    private static final VillagerProfessionKey PROFESSION =
            new VillagerProfessionKey(ResourceLocation.parse("minecraft:mason"));

    private VillagerGoodsPublishState state;

    @BeforeEach
    void startFromAnOpenedSession() {
        this.state = new VillagerGoodsPublishState();
    }

    @Test
    void isCheckDue_whenTheSessionOpens() {
        // Arrange
        // A new state is the opened session

        // Act
        boolean due = this.state.isCheckDue(FIRST_CHECK_GAME_TIME);

        // Assert
        assertTrue(due);
    }

    @Test
    void owesABelongingsBuild_whenTheSessionOpensWithInputsAtTheirDefaults() {
        // Arrange
        // A new state is the opened session, and zero is what its last checked inputs start at

        // Act
        boolean buildDue = this.state.recordBelongingsInputsAndCheckBuildDue(0, 0);

        // Assert
        assertTrue(buildDue);
    }

    @Test
    void isCheckDue_onlyOnceTheIntervalHasPassed() {
        // Arrange
        this.state.scheduleNextCheck(FIRST_CHECK_GAME_TIME);
        long lastTickBeforeDue = FIRST_CHECK_GAME_TIME + VillagerGoodsPublishState.CHECK_INTERVAL_TICKS - 1;

        // Act
        boolean dueBefore = this.state.isCheckDue(lastTickBeforeDue);
        boolean dueAfter = this.state.isCheckDue(lastTickBeforeDue + 1);

        // Assert
        assertFalse(dueBefore);
        assertTrue(dueAfter);
    }

    @Test
    void isNeverCheckDue_whenSendingStopped() {
        // Arrange
        this.state.stopSending();

        // Act
        boolean due = this.state.isCheckDue(Long.MAX_VALUE);

        // Assert
        assertFalse(due);
    }

    @Test
    void owesNoBelongingsBuild_whenNoInputMovedSinceTheLastSend() {
        // Arrange
        this.recordBelongingsAsSent();

        // Act
        boolean buildDue = this.state.recordBelongingsInputsAndCheckBuildDue(PURSE, BACKPACK_VERSION);

        // Assert
        assertFalse(buildDue);
    }

    @Test
    void owesABelongingsBuild_whenThePurseMoved() {
        // Arrange
        this.recordBelongingsAsSent();

        // Act
        boolean buildDue = this.state.recordBelongingsInputsAndCheckBuildDue(PURSE + 1, BACKPACK_VERSION);

        // Assert
        assertTrue(buildDue);
    }

    @Test
    void owesABelongingsBuild_whenTheBackpackVersionMoved() {
        // Arrange
        this.recordBelongingsAsSent();

        // Act
        boolean buildDue = this.state.recordBelongingsInputsAndCheckBuildDue(PURSE, BACKPACK_VERSION + 1);

        // Assert
        assertTrue(buildDue);
    }

    @Test
    void owesTheBelongingsBuildOnce_whenAnInputMovedWithoutChangingWhatWasSent() {
        // Arrange
        this.recordBelongingsAsSent();

        // Act
        boolean buildDueWhenMoved = this.state.recordBelongingsInputsAndCheckBuildDue(PURSE, BACKPACK_VERSION + 1);
        boolean buildDueAtNextCheck = this.state.recordBelongingsInputsAndCheckBuildDue(PURSE, BACKPACK_VERSION + 1);

        // Assert
        assertTrue(buildDueWhenMoved);
        assertFalse(buildDueAtNextCheck);
    }

    @Test
    void differsFromLastSentBelongings_whenNothingWasSentYet() {
        // Arrange
        // A new state is the opened session

        // Act
        boolean differs = this.state.differsFromLastSentBelongings(belongingsWithPurse(PURSE));

        // Assert
        assertTrue(differs);
    }

    @Test
    void doesNotDifferFromLastSentBelongings_whenTheBuildEqualsWhatWasSent() {
        // Arrange
        this.recordBelongingsAsSent();

        // Act
        boolean differs = this.state.differsFromLastSentBelongings(belongingsWithPurse(PURSE));

        // Assert
        assertFalse(differs);
    }

    @Test
    void differsFromLastSentBelongings_whenTheBuildChanged() {
        // Arrange
        this.recordBelongingsAsSent();

        // Act
        boolean differs = this.state.differsFromLastSentBelongings(belongingsWithPurse(PURSE + 1));

        // Assert
        assertTrue(differs);
    }

    @Test
    void owesASupplyDemandBuild_untilTheFirstSnapshotIsSent() {
        // Arrange
        // The first check records the inputs, and nothing has been sent since
        this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION);

        // Act
        boolean buildDue = this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION);

        // Assert
        assertTrue(buildDue);
    }

    @Test
    void owesNoSupplyDemandBuild_whenNoInputMovedSinceTheLastSend() {
        // Arrange
        this.recordSupplyDemandAsSent();

        // Act
        boolean buildDue = this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION);

        // Assert
        assertFalse(buildDue);
    }

    @Test
    void owesASupplyDemandBuild_whenTheProfessionChanged() {
        // Arrange
        this.recordSupplyDemandAsSent();
        VillagerProfessionKey otherProfession = new VillagerProfessionKey(ResourceLocation.parse("minecraft:farmer"));

        // Act
        boolean buildDue = this.state.recordSupplyDemandInputsAndCheckBuildDue(otherProfession, BACKPACK_VERSION);

        // Assert
        assertTrue(buildDue);
    }

    @Test
    void owesASupplyDemandBuild_whenTheBackpackVersionMoved() {
        // Arrange
        this.recordSupplyDemandAsSent();

        // Act
        boolean buildDue = this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION + 1);

        // Assert
        assertTrue(buildDue);
    }

    @Test
    void owesTheSupplyDemandBuildOnce_whenAnInputMovedWithoutChangingWhatWasSent() {
        // Arrange
        this.recordSupplyDemandAsSent();

        // Act
        boolean buildDueWhenMoved =
                this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION + 1);
        boolean buildDueAtNextCheck =
                this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION + 1);

        // Assert
        assertTrue(buildDueWhenMoved);
        assertFalse(buildDueAtNextCheck);
    }

    @Test
    void owesASupplyDemandBuildOnce_whenADataReloadWasMarkedWithNoInputMoved() {
        // Arrange
        this.recordSupplyDemandAsSent();
        this.state.markSupplyDemandForRebuild();

        // Act
        boolean buildDueAfterReload =
                this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION);
        boolean buildDueAtNextCheck =
                this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION);

        // Assert
        assertTrue(buildDueAfterReload);
        assertFalse(buildDueAtNextCheck);
    }

    @Test
    void owesASupplyDemandBuild_whenTheBelongingsCheckRecordedTheMovedBackpackVersionFirst() {
        // Arrange
        this.recordBelongingsAsSent();
        this.recordSupplyDemandAsSent();
        this.state.recordBelongingsInputsAndCheckBuildDue(PURSE, BACKPACK_VERSION + 1);

        // Act
        boolean supplyDemandBuildDue =
                this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION + 1);

        // Assert
        assertTrue(supplyDemandBuildDue);
    }

    @Test
    void differsFromLastSentSupplyDemand_whenNothingWasSentYet() {
        // Arrange
        // A new state is the opened session

        // Act
        boolean differs = this.state.differsFromLastSentSupplyDemand(supplyDemandSelling(1));

        // Assert
        assertTrue(differs);
    }

    @Test
    void doesNotDifferFromLastSentSupplyDemand_whenTheBuildEqualsWhatWasSent() {
        // Arrange
        this.recordSupplyDemandAsSent();

        // Act
        boolean differs = this.state.differsFromLastSentSupplyDemand(supplyDemandSelling(1));

        // Assert
        assertFalse(differs);
    }

    @Test
    void differsFromLastSentSupplyDemand_whenTheBuildChanged() {
        // Arrange
        this.recordSupplyDemandAsSent();

        // Act
        boolean differs = this.state.differsFromLastSentSupplyDemand(supplyDemandSelling(2));

        // Assert
        assertTrue(differs);
    }

    private void recordSupplyDemandAsSent() {
        this.state.recordSupplyDemandInputsAndCheckBuildDue(PROFESSION, BACKPACK_VERSION);
        this.state.recordSupplyDemandSent(supplyDemandSelling(1));
    }

    private static VillagerSupplyDemandSnapshot supplyDemandSelling(int sellableNow) {
        ItemMatch wheat = new ItemMatch.ItemRef(ResourceLocation.parse("minecraft:wheat"));
        VillagerSellableOffer offer = VillagerSellableOffer.builder()
                .match(wheat)
                .sellableNow(sellableNow)
                .build();
        return new VillagerSupplyDemandSnapshot(List.of(offer), List.of());
    }

    private void recordBelongingsAsSent() {
        this.state.recordBelongingsInputsAndCheckBuildDue(PURSE, BACKPACK_VERSION);
        this.state.recordBelongingsSent(belongingsWithPurse(PURSE));
    }

    private static VillagerBelongingsSnapshot belongingsWithPurse(int purseEmeralds) {
        return VillagerBelongingsSnapshot.builder()
                .purseEmeralds(purseEmeralds)
                .kinds(List.of())
                .kindsLeftOut(0)
                .build();
    }

}
