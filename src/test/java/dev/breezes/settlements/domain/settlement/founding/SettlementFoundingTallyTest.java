package dev.breezes.settlements.domain.settlement.founding;

import dev.breezes.settlements.domain.generation.model.geometry.BlockPosition;
import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingStatus.Stage;
import dev.breezes.settlements.domain.settlement.founding.SettlementFoundingTally.FoundingRefusalAction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class SettlementFoundingTallyTest {

    private static final UUID FIRST_VILLAGER = new UUID(0L, 1L);
    private static final UUID SECOND_VILLAGER = new UUID(0L, 2L);
    private static final UUID THIRD_VILLAGER = new UUID(0L, 3L);
    private static final UUID FOURTH_VILLAGER = new UUID(0L, 4L);

    private static final UUID ASHFORD = new UUID(1L, 1L);
    private static final UUID BRAMBLE = new UUID(1L, 2L);

    private static final BlockPosition BELL = new BlockPosition(10, 64, -20);
    private static final BlockPosition OTHER_BELL = new BlockPosition(90, 70, 15);

    private static final long NOW = 5_000L;
    private static final long REPORT_INTERVAL = SettlementFoundingTally.REPORT_INTERVAL.getTicks();
    private static final long REPORT_LIFETIME = SettlementFoundingTally.REPORT_LIFETIME.getTicks();
    private static final long RETRY_DELAY = SettlementFoundingTally.RETRY_DELAY.getTicks();

    /**
     * Two villagers make a bell due.
     */
    private final SettlementFoundingTally tally = new SettlementFoundingTally(2);

    /**
     * The bells whose area is not ready.
     */
    private final Set<BlockPosition> bellsNotReady = new HashSet<>();

    @Test
    void bell_isDueOneFullWaitAfterItReachesTheMinimum_andNotBefore() {
        // Arrange - the first ticket alone starts no wait, so the wait counts from the second
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.refresh(NOW);
        long reached = NOW + REPORT_INTERVAL / 2;
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, reached);
        this.refresh(reached);

        // Act, Assert
        assertEquals(List.of(), this.refresh(reached + REPORT_INTERVAL - 1));
        assertEquals(List.of(BELL), this.refresh(reached + REPORT_INTERVAL));
    }

    @Test
    void repeatedTicketsOfOneVillager_countOnce() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW + 1);
        this.refresh(NOW + 1);

        // Act
        List<BlockPosition> due = this.refresh(NOW + 1 + REPORT_INTERVAL);

        // Assert
        assertEquals(List.of(), due);
    }

    @Test
    void ticketsAtDifferentBells_areNotCountedTogether() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, OTHER_BELL, NOW);
        this.refresh(NOW);

        // Act
        List<BlockPosition> due = this.refresh(NOW + REPORT_INTERVAL);

        // Assert
        assertEquals(List.of(), due);
    }

    @Test
    void ticketFiledAtAnotherBell_leavesTheFirstBell() {
        // Arrange - the first villager is the one each bell needs to reach the minimum
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(THIRD_VILLAGER, OTHER_BELL, NOW);

        // Act
        this.tally.fileFoundingTicket(FIRST_VILLAGER, OTHER_BELL, NOW);
        this.refresh(NOW);

        // Assert
        assertEquals(List.of(OTHER_BELL), this.refresh(NOW + REPORT_INTERVAL));
    }

    @Test
    void ticket_lapsesOnceItsLifetimeHasPassed() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);

        // Act, Assert
        this.refresh(NOW + REPORT_LIFETIME - 1);
        assertEquals(Set.of(BELL), this.tally.bellsWithReports());
        this.refresh(NOW + REPORT_LIFETIME);
        assertEquals(Set.of(), this.tally.bellsWithReports());
    }

    @Test
    void newerTicket_lapsesByItsOwnAge() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW + 1);

        // Act
        this.refresh(NOW + REPORT_LIFETIME);

        // Assert
        assertEquals(Set.of(BELL), this.tally.bellsWithReports());
    }

    @Test
    void missedReport_doesNotInterruptTheWait() {
        // Arrange - only the first villager reports again
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        this.refresh(NOW);
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW + REPORT_INTERVAL);

        // Act - the last tick before the second villager's following report
        List<BlockPosition> due = this.refresh(NOW + 2 * REPORT_INTERVAL - 1);

        // Assert
        assertEquals(List.of(BELL), due);
    }

    @Test
    void wait_startsOver_whenTheTicketsFallBelowTheMinimumAndReturn() {
        // Arrange - the second villager's ticket leaves for another bell halfway through the wait
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        this.refresh(NOW);
        long left = NOW + REPORT_INTERVAL / 2;
        this.tally.fileFoundingTicket(SECOND_VILLAGER, OTHER_BELL, left);
        this.refresh(left);

        // Act
        long returned = left + 1;
        long due = this.firstDueTimeWhileReporting(BELL, returned, FIRST_VILLAGER, SECOND_VILLAGER);

        // Assert
        assertEquals(returned + REPORT_INTERVAL, due);
    }

    @Test
    void wait_countsOnlyWhileTheAreaIsReady() {
        // Arrange - the area is ready at first, then is not, for longer than a whole wait
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        this.refresh(NOW);
        this.bellsNotReady.add(BELL);
        long lastNotReady = NOW + REPORT_INTERVAL + 1;
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, lastNotReady);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, lastNotReady);
        assertEquals(List.of(), this.refresh(lastNotReady));

        // Act
        this.bellsNotReady.clear();
        long due = this.firstDueTimeWhileReporting(BELL, lastNotReady + 1, FIRST_VILLAGER, SECOND_VILLAGER);

        // Assert
        assertEquals(lastNotReady + REPORT_INTERVAL, due);
    }

    @Test
    void dueBell_waitsAgain_whenItsAreaIsNoLongerReady() {
        // Arrange
        long due = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.bellsNotReady.add(BELL);

        // Act
        List<BlockPosition> dueWithoutItsArea = this.refresh(due + 1);
        this.bellsNotReady.clear();

        // Assert
        assertEquals(List.of(), dueWithoutItsArea);
        assertEquals(due + 1 + REPORT_INTERVAL,
                this.firstDueTimeWhileReporting(BELL, due + 2, FIRST_VILLAGER, SECOND_VILLAGER));
    }

    @Test
    void areaThatIsNotReady_holdsBackOnlyItsOwnBell() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(THIRD_VILLAGER, OTHER_BELL, NOW);
        this.tally.fileFoundingTicket(FOURTH_VILLAGER, OTHER_BELL, NOW);
        this.refresh(NOW);

        // Act
        this.bellsNotReady.add(BELL);

        // Assert
        assertEquals(List.of(OTHER_BELL), this.refresh(NOW + REPORT_INTERVAL));
    }

    @Test
    void retryDelay_isNotLengthened_byAnAreaThatIsReadyAgainBeforeItsLastWait() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE, refused);
        this.bellsNotReady.add(BELL);
        this.refresh(refused + 1);

        // Act
        this.bellsNotReady.clear();
        long due = this.firstDueTimeWhileReporting(BELL, refused + 2, FIRST_VILLAGER, SECOND_VILLAGER);

        // Assert
        assertEquals(refused + RETRY_DELAY, due);
    }

    @Test
    void retryLater_makesTheBellDueAgainOnceTheRetryDelayHasPassed() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);

        // Act
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE, refused);

        // Assert - due at once when the delay ends, with no further wait
        assertEquals(refused + RETRY_DELAY,
                this.firstDueTimeWhileReporting(BELL, refused, FIRST_VILLAGER, SECOND_VILLAGER));
    }

    @Test
    void retryLater_startsTheWaitOver_whenTheTicketsFellBelowTheMinimumDuringTheDelay() {
        // Arrange - the second villager's ticket is away at another bell for one refresh
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE, refused);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, OTHER_BELL, refused + 1);
        this.refresh(refused + 1);

        // Act - it returns once the delay has passed
        long returned = refused + RETRY_DELAY;
        long due = this.firstDueTimeWhileReporting(BELL, returned, FIRST_VILLAGER, SECOND_VILLAGER);

        // Assert
        assertEquals(returned + REPORT_INTERVAL, due);
    }

    @Test
    void waitAgain_makesTheBellDueAfterAnotherFullWait() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);

        // Act
        this.tally.applyRefusal(BELL, FoundingRefusalAction.WAIT_AGAIN, refused);

        // Assert
        assertEquals(refused + REPORT_INTERVAL,
                this.firstDueTimeWhileReporting(BELL, refused, FIRST_VILLAGER, SECOND_VILLAGER));
    }

    @Test
    void stayDue_makesTheBellDueAtTheNextRefresh() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);

        // Act
        this.tally.applyRefusal(BELL, FoundingRefusalAction.STAY_DUE, refused);

        // Assert
        assertEquals(List.of(BELL), this.refresh(refused + 1));
    }

    @Test
    void drop_removesTheBellsTickets_soNewOnesStartANewWait() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);

        // Act
        this.tally.applyRefusal(BELL, FoundingRefusalAction.DROP, refused);

        // Assert - the new tickets arrive before any refresh could have noticed the bell was empty
        assertEquals(Set.of(), this.tally.bellsWithReports());
        assertEquals(refused + REPORT_INTERVAL,
                this.firstDueTimeWhileReporting(BELL, refused, FIRST_VILLAGER, SECOND_VILLAGER));
    }

    @Test
    void lateRefusal_postponesNothing_onceTheTicketsNoLongerSuffice() {
        // Arrange - every ticket lapses before the refusal arrives, as during a long survey
        long due = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        long refused = due + REPORT_LIFETIME;
        this.refresh(refused);

        // Act - the villagers file again before the next refresh
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE, refused);

        // Assert - the bell waits as a new one does
        assertEquals(refused + REPORT_INTERVAL,
                this.firstDueTimeWhileReporting(BELL, refused, FIRST_VILLAGER, SECOND_VILLAGER));
    }

    @ParameterizedTest
    @EnumSource(FoundingRefusalAction.class)
    void refusalAtOneBell_leavesTheOtherDue(FoundingRefusalAction refusalAction) {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(THIRD_VILLAGER, OTHER_BELL, NOW);
        this.tally.fileFoundingTicket(FOURTH_VILLAGER, OTHER_BELL, NOW);
        this.refresh(NOW);
        long refused = NOW + REPORT_INTERVAL;

        // Act
        this.tally.applyRefusal(BELL, refusalAction, refused);

        // Assert
        assertTrue(this.refresh(refused).contains(OTHER_BELL));
    }

    @Test
    void dueBells_canBeDroppedWhileGoingThroughThem() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        this.tally.fileFoundingTicket(THIRD_VILLAGER, OTHER_BELL, NOW);
        this.tally.fileFoundingTicket(FOURTH_VILLAGER, OTHER_BELL, NOW);
        this.refresh(NOW);
        List<BlockPosition> due = this.refresh(NOW + REPORT_INTERVAL);

        // Act
        for (BlockPosition bell : due) {
            this.tally.dropBell(bell);
        }

        // Assert
        assertEquals(Set.of(BELL, OTHER_BELL), Set.copyOf(due));
        assertEquals(Set.of(), this.tally.bellsWithReports());
    }

    @Test
    void rejectsAMinimumThatNoTicketWouldHaveToMeet() {
        // Act, Assert
        assertThrows(IllegalArgumentException.class, () -> new SettlementFoundingTally(0));
    }

    @Test
    void membersOfOtherSettlements_neverCountTowardTheMinimum() {
        // Arrange - one founding ticket short of the minimum, however many members meet there
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.countMemberOfOtherSettlement(SECOND_VILLAGER, BELL, ASHFORD, NOW);
        this.tally.countMemberOfOtherSettlement(THIRD_VILLAGER, BELL, ASHFORD, NOW);
        this.refresh(NOW);

        // Act
        List<BlockPosition> due = this.refresh(NOW + REPORT_INTERVAL);

        // Assert
        assertEquals(List.of(), due);
        assertEquals(status(1, Stage.GATHERING, 2, ASHFORD), this.statusOf(BELL));
    }

    @Test
    void bellWithOnlyMembers_showsThem_andIsDroppedWithTheBell() {
        // Act
        this.tally.countMemberOfOtherSettlement(FIRST_VILLAGER, BELL, ASHFORD, NOW);

        // Assert
        assertEquals(status(0, Stage.GATHERING, 1, ASHFORD), this.statusOf(BELL));
        assertEquals(Set.of(BELL), this.tally.bellsWithReports());
        this.tally.dropBell(BELL);
        assertTrue(this.tally.isEmpty());
        assertEquals(Map.of(), this.tally.statusesByBell());
    }

    @Test
    void membersOfDifferentSettlements_haveNoSharedSettlement() {
        // Act
        this.tally.countMemberOfOtherSettlement(FIRST_VILLAGER, BELL, ASHFORD, NOW);
        this.tally.countMemberOfOtherSettlement(SECOND_VILLAGER, BELL, BRAMBLE, NOW);

        // Assert
        assertEquals(status(0, Stage.GATHERING, 2, null), this.statusOf(BELL));
    }

    @Test
    void laterReport_replacesTheEarlierOne_whicheverKindItWas() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        this.tally.countMemberOfOtherSettlement(SECOND_VILLAGER, BELL, ASHFORD, NOW);

        // Act - the first villager joins a settlement, and the second leaves its own
        this.tally.countMemberOfOtherSettlement(FIRST_VILLAGER, BELL, BRAMBLE, NOW + 1);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW + 1);

        // Assert
        assertEquals(status(1, Stage.GATHERING, 1, BRAMBLE), this.statusOf(BELL));
    }

    @Test
    void withdrawnReport_noLongerCounts() {
        // Arrange
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);

        // Act
        this.tally.withdrawReport(FIRST_VILLAGER);

        // Assert
        assertTrue(this.tally.isEmpty());
    }

    @Test
    void memberReport_lapsesAsATicketDoes() {
        // Arrange
        this.tally.countMemberOfOtherSettlement(FIRST_VILLAGER, BELL, ASHFORD, NOW);

        // Act, Assert
        this.refresh(NOW + REPORT_LIFETIME - 1);
        assertEquals(Set.of(BELL), this.tally.bellsWithReports());
        this.refresh(NOW + REPORT_LIFETIME);
        assertTrue(this.tally.isEmpty());
    }

    @Test
    void stage_isGatheringBelowTheMinimum_andBeingFoundedFromIt() {
        // Act, Assert
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, NOW);
        assertEquals(status(1, Stage.GATHERING, 0, null), this.statusOf(BELL));
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, NOW);
        assertEquals(status(2, Stage.BEING_FOUNDED, 0, null), this.statusOf(BELL));
    }

    @ParameterizedTest
    @CsvSource({
            "RETRY_LATER_SHORT_OF_LAND, TOO_LITTLE_FREE_LAND",
            "RETRY_LATER_AFTER_FAILURE, FAILED",
    })
    void refusal_isShown_untilTheNextFoundingIsUnderWay(FoundingRefusalAction refusalAction, Stage shown) {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.tally.applyRefusal(BELL, refusalAction, refused);
        assertEquals(shown, this.statusOf(BELL).stage());

        // Act - the retry comes due, is refused on the spot for another reason, and only then gets under way
        long due = this.firstDueTimeWhileReporting(BELL, refused, FIRST_VILLAGER, SECOND_VILLAGER);
        assertEquals(shown, this.statusOf(BELL).stage());
        this.tally.applyRefusal(BELL, FoundingRefusalAction.WAIT_AGAIN, due);
        assertEquals(shown, this.statusOf(BELL).stage());
        this.tally.clearRefusalForStartedFounding(BELL);

        // Assert
        assertEquals(Stage.BEING_FOUNDED, this.statusOf(BELL).stage());
    }

    @Test
    void refusal_isReplaced_byTheNextOne() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_SHORT_OF_LAND, refused);

        // Act
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_AFTER_FAILURE, refused + 1);

        // Assert
        assertEquals(Stage.FAILED, this.statusOf(BELL).stage());
    }

    @Test
    void refusal_isNoLongerShown_onceAFoundingIsFoundAlreadyInFlight() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_SHORT_OF_LAND, refused);

        // Act
        this.tally.applyRefusal(BELL, FoundingRefusalAction.STAY_DUE, refused);

        // Assert
        assertEquals(Stage.BEING_FOUNDED, this.statusOf(BELL).stage());
    }

    @Test
    void refusal_isForgotten_onceTheTicketsNoLongerSuffice() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_SHORT_OF_LAND, refused);
        this.tally.withdrawReport(SECOND_VILLAGER);
        this.refresh(refused + 1);
        assertEquals(Stage.GATHERING, this.statusOf(BELL).stage());

        // Act
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, refused + 2);
        this.refresh(refused + 2);

        // Assert
        assertEquals(Stage.BEING_FOUNDED, this.statusOf(BELL).stage());
    }

    @Test
    void lateRefusal_isNotShown_onceTheTicketsNoLongerSuffice() {
        // Arrange
        long due = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        long refused = due + REPORT_LIFETIME;
        this.refresh(refused);

        // Act - the villagers file again before the next refresh
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_SHORT_OF_LAND, refused);
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, refused);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, refused);

        // Assert
        assertEquals(Stage.BEING_FOUNDED, this.statusOf(BELL).stage());
    }

    @Test
    void droppedBell_forgetsItsRefusal() {
        // Arrange
        long refused = this.makeDue(BELL, FIRST_VILLAGER, SECOND_VILLAGER);
        this.tally.applyRefusal(BELL, FoundingRefusalAction.RETRY_LATER_SHORT_OF_LAND, refused);

        // Act
        this.tally.dropBell(BELL);
        this.tally.fileFoundingTicket(FIRST_VILLAGER, BELL, refused);
        this.tally.fileFoundingTicket(SECOND_VILLAGER, BELL, refused);

        // Assert
        assertEquals(Stage.BEING_FOUNDED, this.statusOf(BELL).stage());
    }

    private SettlementFoundingStatus statusOf(BlockPosition bell) {
        return this.tally.statusesByBell().get(bell);
    }

    private static SettlementFoundingStatus status(int unassigned, Stage stage, int members,
                                                   @Nullable UUID sharedSettlementId) {
        return SettlementFoundingStatus.builder()
                .unassignedVillagers(unassigned)
                .stage(stage)
                .membersOfOtherSettlements(members)
                .sharedOtherSettlementId(sharedSettlementId)
                .build();
    }

    private List<BlockPosition> refresh(long gameTime) {
        return this.tally.refreshDueBells(gameTime, bell -> !this.bellsNotReady.contains(bell));
    }

    /**
     * Files the villagers' tickets at NOW and returns the game time at which they have made the bell due.
     */
    private long makeDue(BlockPosition bell, UUID... villagers) {
        for (UUID villager : villagers) {
            this.tally.fileFoundingTicket(villager, bell, NOW);
        }
        this.refresh(NOW);
        long due = NOW + REPORT_INTERVAL;
        assertEquals(List.of(bell), this.refresh(due));
        return due;
    }

    /**
     * Refreshes the tally on every tick from the given game time, with the villagers filing tickets for the bell at
     * every report interval from then on, and returns the first game time at which the bell is due.
     */
    private long firstDueTimeWhileReporting(BlockPosition bell, long from, UUID... villagers) {
        long limit = from + 2 * (RETRY_DELAY + REPORT_INTERVAL);
        for (long gameTime = from; gameTime <= limit; gameTime++) {
            if ((gameTime - from) % REPORT_INTERVAL == 0) {
                for (UUID villager : villagers) {
                    this.tally.fileFoundingTicket(villager, bell, gameTime);
                }
            }
            if (this.refresh(gameTime).contains(bell)) {
                return gameTime;
            }
        }
        return fail("The bell never became due");
    }

}
