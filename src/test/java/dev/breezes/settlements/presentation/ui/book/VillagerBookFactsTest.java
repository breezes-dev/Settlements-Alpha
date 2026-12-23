package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.application.ui.book.VillagerHungerCategory;
import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerNatureSnapshot;
import dev.breezes.settlements.application.ui.book.VillagerPersonaState;
import dev.breezes.settlements.application.ui.book.day.VillagerDayBlockStanding;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFiller;
import dev.breezes.settlements.application.ui.book.day.VillagerDayFixtures;
import dev.breezes.settlements.application.ui.book.day.VillagerDayIntendedBehavior;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlan;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanBlock;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanDay;
import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayProgressSnapshot;
import dev.breezes.settlements.application.ui.book.day.VillagerDayRecordSnapshot;
import dev.breezes.settlements.application.ui.book.pets.VillagerPetsSnapshot;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.personality.OriginType;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerBookFactsTest {

    @Test
    void equalInGroups_whenOnlyAnotherGroupChanged() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5)).withNature(nature());
        VillagerBookFacts latest = shown.withLiveFacts(liveFacts(6));

        // Act
        boolean equal = latest.equalsInGroups(shown, Set.of(VillagerBookFacts.Group.NATURE));

        // Assert
        assertTrue(equal);
    }

    @Test
    void unequalInGroups_whenAGivenGroupChanged() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5)).withNature(nature());
        VillagerBookFacts latest = shown.withLiveFacts(liveFacts(6));

        // Act
        boolean equal = latest.equalsInGroups(shown,
                Set.of(VillagerBookFacts.Group.LIVE_FACTS, VillagerBookFacts.Group.NATURE));

        // Assert
        assertFalse(equal);
    }

    @Test
    void unequalInGroups_whenAGivenGroupFirstArrives() {
        // Arrange
        VillagerBookFacts latest = VillagerBookFacts.NONE.withNature(nature());

        // Act
        boolean equal = latest.equalsInGroups(VillagerBookFacts.NONE, Set.of(VillagerBookFacts.Group.NATURE));

        // Assert
        assertFalse(equal);
    }

    @Test
    void equalInGroups_forEqualButSeparatelyBuiltFacts() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5));
        VillagerBookFacts latest = VillagerBookFacts.NONE.withLiveFacts(liveFacts(5));

        // Act
        boolean equal = latest.equalsInGroups(shown, Set.of(VillagerBookFacts.Group.LIVE_FACTS));

        // Assert
        assertTrue(equal);
    }

    @Test
    void unequalInGroups_whenThePetsChanged() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withPets(pets(0));
        VillagerBookFacts latest = shown.withPets(pets(1));

        // Act
        boolean equal = latest.equalsInGroups(shown, Set.of(VillagerBookFacts.Group.PETS));

        // Assert
        assertFalse(equal);
    }

    @Test
    void unequalInGroups_whenWhichPetsCanBeFoundChanged_andThePetsDidNot() {
        // Arrange
        VillagerBookFacts shown = VillagerBookFacts.NONE.withPets(pets(0))
                .withFindablePets(new VillagerFindablePets(Set.of()));
        VillagerBookFacts latest = shown.withFindablePets(new VillagerFindablePets(Set.of(new UUID(0, 1))));

        // Act and assert
        assertFalse(latest.equalsInGroups(shown, Set.of(VillagerBookFacts.Group.FINDABLE_PETS)));
        assertTrue(latest.equalsInGroups(shown, Set.of(VillagerBookFacts.Group.PETS)));
    }

    @Test
    void withoutPets_clearsOnlyThePets_andWhichOfThemCanBeFound() {
        // Arrange
        VillagerBookFacts facts = VillagerBookFacts.NONE.withNature(nature()).withPets(pets(0))
                .withFindablePets(new VillagerFindablePets(Set.of(new UUID(0, 1))));

        // Act
        VillagerBookFacts cleared = facts.withoutPets();

        // Assert
        assertEquals(VillagerBookFacts.builder().nature(nature()).build(), cleared);
    }

    @Test
    void receivingAGroup_keepsTheOtherGroups() {
        // Arrange
        VillagerLiveFactsSnapshot liveFacts = liveFacts(5);
        VillagerNatureSnapshot nature = nature();

        // Act
        VillagerBookFacts natureAfterLiveFacts = VillagerBookFacts.NONE.withLiveFacts(liveFacts).withNature(nature);
        VillagerBookFacts liveFactsAfterNature = VillagerBookFacts.NONE.withNature(nature).withLiveFacts(liveFacts);

        // Assert
        assertEquals(VillagerBookFacts.builder().liveFacts(liveFacts).nature(nature).build(), natureAfterLiveFacts);
        assertEquals(VillagerBookFacts.builder().liveFacts(liveFacts).nature(nature).build(), liveFactsAfterNature);
    }

    @Test
    void newTodaySerial_dropsHeldProgressAndRecord() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);

        // Act
        VillagerBookFacts replaced = facts.withDayPlan(todayPlan(4, twoBlockPlan()));

        // Assert
        assertEquals(4, replaced.todayPlan().planSerial());
        assertNull(replaced.dayProgress());
        assertNull(replaced.dayRecord());
    }

    @Test
    void construction_rejectsATodayPlanForTomorrow() {
        // Arrange
        VillagerBookFacts.VillagerBookFactsBuilder builder = VillagerBookFacts.builder()
                .todayPlan(tomorrowPlan(twoBlockPlanWithoutInstallation()));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_rejectsATomorrowPlanForToday() {
        // Arrange
        VillagerBookFacts.VillagerBookFactsBuilder builder = VillagerBookFacts.builder()
                .tomorrowPlan(todayPlan(3, twoBlockPlan()));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_rejectsProgressWithoutATodayPlanOfItsSerial() {
        // Arrange
        VillagerBookFacts.VillagerBookFactsBuilder builder = VillagerBookFacts.builder()
                .todayPlan(todayPlan(3, twoBlockPlan()))
                .dayProgress(validProgress(4));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_rejectsARecordWithoutATodayPlanOfItsSerial() {
        // Arrange
        VillagerBookFacts.VillagerBookFactsBuilder builder = VillagerBookFacts.builder().dayRecord(record(3));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void sameSerialResend_keepsHeldProgressAndRecord() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);
        VillagerDayPlanSnapshot resent = todayPlan(3, twoBlockPlan());

        // Act
        VillagerBookFacts replaced = facts.withDayPlan(resent);

        // Assert
        assertSame(resent, replaced.todayPlan());
        assertEquals(facts.dayProgress(), replaced.dayProgress());
        assertEquals(facts.dayRecord(), replaced.dayRecord());
    }

    @Test
    void absentTodayPlanWithNewSerial_dropsProgressAndRecord() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);

        // Act
        VillagerBookFacts replaced = facts.withDayPlan(absentTodayPlan());

        // Assert
        assertEquals(0, replaced.todayPlan().planSerial());
        assertNull(replaced.dayProgress());
        assertNull(replaced.dayRecord());
    }

    @Test
    void noPlanResend_dropsProgressAndRecordHeldForTheEarlierNoPlanDay() {
        // Arrange: serial 0 names no installation, so a new day's no-plan snapshot must not keep yesterday's record
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(absentTodayPlan())
                .withDayProgress(VillagerDayFixtures.progressBuilder().planSerial(0).build())
                .withDayRecord(VillagerDayFixtures.recordBuilder().planSerial(0).build());
        assertNotNull(facts.dayRecord());

        // Act
        VillagerBookFacts replaced = facts.withDayPlan(absentTodayPlan());

        // Assert
        assertNull(replaced.dayProgress());
        assertNull(replaced.dayRecord());
    }

    @Test
    void tomorrowPlan_replacesOnlyTomorrowsPlan() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);
        VillagerDayPlanSnapshot tomorrow = tomorrowPlan(twoBlockPlanWithoutInstallation());

        // Act
        VillagerBookFacts replaced = facts.withDayPlan(tomorrow);

        // Assert
        assertSame(tomorrow, replaced.tomorrowPlan());
        assertEquals(facts.toBuilder().tomorrowPlan(tomorrow).build(), replaced);
    }

    @Test
    void absentTomorrowPlan_isHeldAndDiffersFromNotHeld() {
        // Arrange
        VillagerDayPlanSnapshot absent = VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TOMORROW).planSerial(0).plan(null).build();

        // Act
        VillagerBookFacts held = VillagerBookFacts.NONE.withDayPlan(absent);

        // Assert
        assertNotNull(held.tomorrowPlan());
        assertNull(held.tomorrowPlan().plan());
        assertFalse(held.equalsInGroups(VillagerBookFacts.NONE, Set.of(VillagerBookFacts.Group.TOMORROW_PLAN)));
    }

    @Test
    void progressWithNoTodayPlanHeld_isIgnored() {
        // Act
        VillagerBookFacts after = VillagerBookFacts.NONE.withDayProgress(validProgress(3));

        // Assert
        assertSame(VillagerBookFacts.NONE, after);
    }

    @Test
    void progressForAnotherSerial_keepsTheHeldProgress() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);

        // Act
        VillagerBookFacts after = facts.withDayProgress(validProgress(4));

        // Assert
        assertSame(facts, after);
    }

    @Test
    void recordForAnotherSerial_isIgnored() {
        // Arrange
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(todayPlan(3, twoBlockPlan()));

        // Act
        VillagerBookFacts after = facts.withDayRecord(record(4));

        // Assert
        assertSame(facts, after);
    }

    @Test
    void recordWithNoTodayPlanHeld_isIgnored() {
        // Act
        VillagerBookFacts after = VillagerBookFacts.NONE.withDayRecord(record(3));

        // Assert
        assertSame(VillagerBookFacts.NONE, after);
    }

    @Test
    void recordForTheHeldSerial_isHeld() {
        // Arrange
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(todayPlan(3, twoBlockPlan()));
        VillagerDayRecordSnapshot record = record(3);

        // Act
        VillagerBookFacts after = facts.withDayRecord(record);

        // Assert
        assertSame(record, after.dayRecord());
    }

    @Test
    void progressPassingEveryCheck_isHeld() {
        // Arrange
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(todayPlan(3, twoBlockPlan()));
        VillagerDayProgressSnapshot progress = validProgress(3);

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertSame(progress, after.dayProgress());
    }

    @Test
    void progressForAnAbsentPlanWithNoStandings_isHeld() {
        // Arrange
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(absentTodayPlan());
        VillagerDayProgressSnapshot progress = VillagerDayFixtures.progressBuilder().planSerial(0).build();

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertSame(progress, after.dayProgress());
    }

    @Test
    void progressWithTooFewStandings_isDroppedAndClearsHeldProgress() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);
        VillagerDayProgressSnapshot progress = progressBuilder(3)
                .standings(List.of(actionStanding(AgendaBlockPosition.AHEAD)))
                .build();

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertNull(after.dayProgress());
        assertEquals(facts.dayRecord(), after.dayRecord());
    }

    @Test
    void progressWithAnActionStandingOnABlockWithoutAnAction_isDroppedAndClearsHeldProgress() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);
        VillagerDayProgressSnapshot progress = progressBuilder(3)
                .standings(List.of(actionStanding(AgendaBlockPosition.AHEAD),
                        actionStanding(AgendaBlockPosition.AHEAD)))
                .build();

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertNull(after.dayProgress());
    }

    @Test
    void progressWithoutAnActionStandingOnABlockWithAnAction_isDroppedAndClearsHeldProgress() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);
        VillagerDayProgressSnapshot progress = progressBuilder(3)
                .standings(List.of(noActionStanding(AgendaBlockPosition.AHEAD),
                        noActionStanding(AgendaBlockPosition.AHEAD)))
                .build();

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertNull(after.dayProgress());
    }

    @Test
    void progressWithTwoCurrentBlocks_isDroppedAndClearsHeldProgress() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);
        VillagerDayProgressSnapshot progress = progressBuilder(3)
                .standings(List.of(actionStanding(AgendaBlockPosition.CURRENT),
                        noActionStanding(AgendaBlockPosition.CURRENT)))
                .build();

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertNull(after.dayProgress());
    }

    @Test
    void progressWithOneCurrentBlock_isHeld() {
        // Arrange
        VillagerBookFacts facts = VillagerBookFacts.NONE.withDayPlan(todayPlan(3, twoBlockPlan()));
        VillagerDayProgressSnapshot progress = progressBuilder(3)
                .standings(List.of(actionStanding(AgendaBlockPosition.CURRENT),
                        noActionStanding(AgendaBlockPosition.AHEAD)))
                .build();

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertSame(progress, after.dayProgress());
    }

    @Test
    void progressWithTheWrongNumberOfChanceFlags_isDroppedAndClearsHeldProgress() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3);
        VillagerDayProgressSnapshot progress = progressBuilder(3).openChances(List.of(true)).build();

        // Act
        VillagerBookFacts after = facts.withDayProgress(progress);

        // Assert
        assertNull(after.dayProgress());
    }

    @Test
    void withoutDayFacts_clearsAllFourDayGroupsAndKeepsTheRest() {
        // Arrange
        VillagerBookFacts facts = factsHoldingEverythingForSerial(3)
                .withDayPlan(tomorrowPlan(twoBlockPlanWithoutInstallation()))
                .withNature(nature());

        // Act
        VillagerBookFacts cleared = facts.withoutDayFacts();

        // Assert
        assertEquals(VillagerBookFacts.builder().nature(nature()).build(), cleared);
    }

    @Test
    void equalsInGroups_comparesEachDayGroupOnItsOwn() {
        // Arrange
        VillagerBookFacts held = factsHoldingEverythingForSerial(3)
                .withDayPlan(tomorrowPlan(twoBlockPlanWithoutInstallation()));
        VillagerBookFacts changedToday = held.withDayPlan(todayPlan(4, twoBlockPlan()));
        VillagerBookFacts changedTomorrow = held.toBuilder().tomorrowPlan(null).build();
        VillagerBookFacts changedProgress = held.toBuilder().dayProgress(null).build();
        VillagerBookFacts changedRecord = held.toBuilder().dayRecord(null).build();

        // Act
        boolean todayDiffers = !held.equalsInGroups(changedToday, Set.of(VillagerBookFacts.Group.TODAY_PLAN));
        boolean tomorrowDiffers = !held.equalsInGroups(changedTomorrow, Set.of(VillagerBookFacts.Group.TOMORROW_PLAN));
        boolean progressDiffers = !held.equalsInGroups(changedProgress, Set.of(VillagerBookFacts.Group.DAY_PROGRESS));
        boolean recordDiffers = !held.equalsInGroups(changedRecord, Set.of(VillagerBookFacts.Group.DAY_RECORD));
        boolean otherGroupsEqual = held.equalsInGroups(changedProgress, Set.of(VillagerBookFacts.Group.DAY_RECORD,
                VillagerBookFacts.Group.TODAY_PLAN, VillagerBookFacts.Group.TOMORROW_PLAN));

        // Assert
        assertTrue(todayDiffers);
        assertTrue(tomorrowDiffers);
        assertTrue(progressDiffers);
        assertTrue(recordDiffers);
        assertTrue(otherGroupsEqual);
    }

    private static VillagerPetsSnapshot pets(int petsLeftOut) {
        return VillagerPetsSnapshot.builder().pets(List.of()).petsLeftOut(petsLeftOut).countLimits(List.of()).build();
    }

    private static VillagerBookFacts factsHoldingEverythingForSerial(int planSerial) {
        return VillagerBookFacts.NONE
                .withDayPlan(todayPlan(planSerial, twoBlockPlan()))
                .withDayProgress(validProgress(planSerial))
                .withDayRecord(record(planSerial));
    }

    /**
     * Builds a plan with two blocks, an action only in the first block, and two chances.
     */
    private static VillagerDayPlan twoBlockPlan() {
        return twoBlockPlanBuilder().build();
    }

    private static VillagerDayPlan twoBlockPlanWithoutInstallation() {
        return twoBlockPlanBuilder().installedAt(null).build();
    }

    private static VillagerDayPlan.VillagerDayPlanBuilder twoBlockPlanBuilder() {
        VillagerDayPlanBlock actionBlock = VillagerDayPlanBlock.builder()
                .anchor(VillagerDayFixtures.at(7000))
                .action(VillagerDayIntendedBehavior.builder().behaviorIndex(0).reason("").build())
                .filler(VillagerDayFiller.ambientOnly())
                .intention(null)
                .build();
        VillagerDayPlanBlock actionlessBlock = VillagerDayPlanBlock.builder()
                .anchor(VillagerDayFixtures.at(9000))
                .action(null)
                .filler(VillagerDayFiller.ambientOnly())
                .intention(null)
                .build();
        VillagerDayIntendedBehavior chance = VillagerDayIntendedBehavior.builder().behaviorIndex(0).reason("").build();
        return VillagerDayFixtures.planBuilder()
                .blocks(List.of(actionBlock, actionlessBlock))
                .chances(List.of(chance, chance))
                .behaviors(List.of(VillagerDayFixtures.behavior("shear_sheep")));
    }

    private static VillagerDayPlanSnapshot todayPlan(int planSerial, VillagerDayPlan plan) {
        return VillagerDayPlanSnapshot.builder()
                .day(VillagerDayPlanDay.TODAY).planSerial(planSerial).plan(plan).build();
    }

    private static VillagerDayPlanSnapshot absentTodayPlan() {
        return VillagerDayPlanSnapshot.builder().day(VillagerDayPlanDay.TODAY).planSerial(0).plan(null).build();
    }

    private static VillagerDayPlanSnapshot tomorrowPlan(VillagerDayPlan plan) {
        return VillagerDayPlanSnapshot.builder().day(VillagerDayPlanDay.TOMORROW).planSerial(0).plan(plan).build();
    }

    /**
     * Creates a progress builder with defaults that agree with {@link #twoBlockPlan()}.
     */
    private static VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder progressBuilder(int planSerial) {
        return VillagerDayFixtures.progressBuilder()
                .planSerial(planSerial)
                .standings(List.of(actionStanding(AgendaBlockPosition.AHEAD),
                        noActionStanding(AgendaBlockPosition.AHEAD)))
                .openChances(List.of(true, false));
    }

    private static VillagerDayProgressSnapshot validProgress(int planSerial) {
        return progressBuilder(planSerial).build();
    }

    private static VillagerDayBlockStanding actionStanding(AgendaBlockPosition position) {
        return VillagerDayBlockStanding.builder()
                .position(position)
                .actionStanding(AgendaActionStanding.UPCOMING)
                .build();
    }

    private static VillagerDayBlockStanding noActionStanding(AgendaBlockPosition position) {
        return VillagerDayBlockStanding.builder().position(position).actionStanding(null).build();
    }

    private static VillagerDayRecordSnapshot record(int planSerial) {
        return VillagerDayFixtures.recordBuilder().planSerial(planSerial).build();
    }

    private static VillagerLiveFactsSnapshot liveFacts(int reputation) {
        return VillagerLiveFactsSnapshot.builder()
                .origin(OriginType.WORLDGEN)
                .hungerCategory(VillagerHungerCategory.WELL_FED)
                .hungerPercent(90)
                .reputation(reputation)
                .tradeExperience(0)
                .build();
    }

    private static VillagerNatureSnapshot nature() {
        return VillagerNatureSnapshot.builder()
                .personaState(VillagerPersonaState.OFF)
                .geneValues(Collections.nCopies(GeneType.VALUES.length, 0.5))
                .build();
    }

}
