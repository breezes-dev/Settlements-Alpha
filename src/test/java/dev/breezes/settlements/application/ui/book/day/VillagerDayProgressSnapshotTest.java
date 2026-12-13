package dev.breezes.settlements.application.ui.book.day;

import dev.breezes.settlements.application.ai.agenda.AgendaActionStanding;
import dev.breezes.settlements.application.ai.agenda.AgendaBlockPosition;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

class VillagerDayProgressSnapshotTest {

    @Test
    void construction_reasonExactlyWhenChancesExistAndNoneIsOpen_isAccepted() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.progressBuilder()
                .openChances(List.of(false, false))
                .noChanceReason(VillagerDayNoChanceReason.REST)
                .build());
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.progressBuilder()
                .openChances(List.of(false, true))
                .noChanceReason(null)
                .build());
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.progressBuilder()
                .openChances(List.of())
                .noChanceReason(null)
                .build());
    }

    @Test
    void construction_noOpenChanceWithoutReason_isRejected() {
        // Arrange
        VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder builder = VillagerDayFixtures.progressBuilder()
                .openChances(List.of(false))
                .noChanceReason(null);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_reasonWithAnOpenChanceOrNoChances_isRejected() {
        // Arrange
        VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder openChance =
                VillagerDayFixtures.progressBuilder()
                .openChances(List.of(false, true))
                .noChanceReason(VillagerDayNoChanceReason.NOT_NOW);
        VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder noChances = VillagerDayFixtures.progressBuilder()
                .openChances(List.of())
                .noChanceReason(VillagerDayNoChanceReason.NOT_NOW);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, openChance::build);
        Assertions.assertThrows(IllegalArgumentException.class, noChances::build);
    }

    @Test
    void construction_noPlanWithStandingsOrFlags_isRejected() {
        // Arrange
        VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder withStanding =
                VillagerDayFixtures.progressBuilder()
                .planSerial(0)
                .standings(List.of(VillagerDayBlockStanding.builder().position(AgendaBlockPosition.AHEAD).build()));
        VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder withFlag = VillagerDayFixtures.progressBuilder()
                .planSerial(0)
                .openChances(List.of(true));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, withStanding::build);
        Assertions.assertThrows(IllegalArgumentException.class, withFlag::build);
        Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.progressBuilder().planSerial(0).build());
    }

    @Test
    void standing_endedActionWithAnyOutcome_isAcceptedWithStartExactlyWhenItStarted() {
        // Act & Assert
        for (VillagerDayOutcome outcome : VillagerDayOutcome.values()) {
            Assertions.assertDoesNotThrow(() -> VillagerDayFixtures.endedStanding(outcome), outcome.name());
        }
    }

    @Test
    void standing_endedActionWithoutOutcome_isRejected() {
        // Arrange
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder builder = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.RESOLVED)
                .actionStanding(AgendaActionStanding.ENDED)
                .actionEndedAt(new CivilDateTime(1L));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void standing_endedActionWithoutEnd_isRejected() {
        // Arrange
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder builder = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.RESOLVED)
                .actionStanding(AgendaActionStanding.ENDED)
                .outcome(VillagerDayOutcome.COULD_NOT);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void standing_outcomeOnAnActionThatHasNotEnded_isRejected() {
        // Arrange
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder builder = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.CURRENT)
                .actionStanding(AgendaActionStanding.WAITING)
                .outcome(VillagerDayOutcome.FINISHED);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void standing_endOnAnActionThatHasNotEnded_isRejected() {
        // Arrange
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder builder = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.CURRENT)
                .actionStanding(AgendaActionStanding.WAITING)
                .actionEndedAt(new CivilDateTime(1L));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void standing_skippedAtInstallation_requiresAResolvedBlock() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> standing(AgendaBlockPosition.RESOLVED,
                AgendaActionStanding.SKIPPED_AT_INSTALLATION));
        Assertions.assertThrows(IllegalArgumentException.class, () -> standing(AgendaBlockPosition.AHEAD,
                AgendaActionStanding.SKIPPED_AT_INSTALLATION));
        Assertions.assertThrows(IllegalArgumentException.class, () -> standing(AgendaBlockPosition.CURRENT,
                AgendaActionStanding.SKIPPED_AT_INSTALLATION));
    }

    @Test
    void standing_waiting_requiresTheCurrentBlock() {
        // Act & Assert
        Assertions.assertDoesNotThrow(() -> standing(AgendaBlockPosition.CURRENT,
                AgendaActionStanding.WAITING));
        Assertions.assertThrows(IllegalArgumentException.class, () -> standing(AgendaBlockPosition.AHEAD,
                AgendaActionStanding.WAITING));
        Assertions.assertThrows(IllegalArgumentException.class, () -> standing(AgendaBlockPosition.RESOLVED,
                AgendaActionStanding.WAITING));
    }

    @Test
    void standing_running_refusesABlockAhead() {
        // Arrange
        CivilDateTime start = new CivilDateTime(1L);

        // Act & Assert
        Assertions.assertDoesNotThrow(() -> runningStanding(AgendaBlockPosition.CURRENT, start));
        Assertions.assertDoesNotThrow(() -> runningStanding(AgendaBlockPosition.RESOLVED, start));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> runningStanding(AgendaBlockPosition.AHEAD, start));
    }

    @Test
    void standing_runningActionWithoutStart_isRejected() {
        // Arrange
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder builder = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.CURRENT)
                .actionStanding(AgendaActionStanding.RUNNING);

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void standing_startOnAnActionThatNeverStarted_isRejected() {
        // Arrange
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder pending = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.AHEAD)
                .actionStanding(AgendaActionStanding.UPCOMING)
                .actionStartedAt(new CivilDateTime(1L));
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder neverStarted = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.RESOLVED)
                .actionStanding(AgendaActionStanding.ENDED)
                .actionStartedAt(new CivilDateTime(1L))
                .outcome(VillagerDayOutcome.NO_TIME)
                .actionEndedAt(new CivilDateTime(2L));
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder noAction = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.AHEAD)
                .actionStartedAt(new CivilDateTime(1L));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, pending::build);
        Assertions.assertThrows(IllegalArgumentException.class, neverStarted::build);
        Assertions.assertThrows(IllegalArgumentException.class, noAction::build);
    }

    @Test
    void standing_endedActionThatStartedWithoutStart_isRejected() {
        // Arrange
        VillagerDayBlockStanding.VillagerDayBlockStandingBuilder builder = VillagerDayBlockStanding.builder()
                .position(AgendaBlockPosition.RESOLVED)
                .actionStanding(AgendaActionStanding.ENDED)
                .outcome(VillagerDayOutcome.FINISHED)
                .actionEndedAt(new CivilDateTime(2L));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    private static VillagerDayBlockStanding standing(AgendaBlockPosition position,
                                                     AgendaActionStanding actionStanding) {
        return VillagerDayBlockStanding.builder().position(position).actionStanding(actionStanding).build();
    }

    private static VillagerDayBlockStanding runningStanding(AgendaBlockPosition position, CivilDateTime start) {
        return VillagerDayBlockStanding.builder()
                .position(position)
                .actionStanding(AgendaActionStanding.RUNNING)
                .actionStartedAt(start)
                .build();
    }

    @Test
    void construction_standingsPastCap_areRejected() {
        // Arrange
        VillagerDayBlockStanding standing = VillagerDayFixtures.endedStanding(VillagerDayOutcome.FINISHED);
        VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder builder = VillagerDayFixtures.progressBuilder()
                .standings(Collections.nCopies(VillagerDayLimits.MAX_BLOCKS + 1, standing));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void construction_openChanceFlagsPastCap_areRejected() {
        // Arrange
        VillagerDayProgressSnapshot.VillagerDayProgressSnapshotBuilder builder = VillagerDayFixtures.progressBuilder()
                .openChances(Collections.nCopies(VillagerDayLimits.MAX_CHANCES + 1, true));

        // Act & Assert
        Assertions.assertThrows(IllegalArgumentException.class, builder::build);
    }

}
