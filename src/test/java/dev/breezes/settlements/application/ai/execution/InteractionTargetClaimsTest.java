package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.execution.ForegroundRunId;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InteractionTargetClaimsTest {

    private static final ClockTicks CEILING = ClockTicks.of(1_000);
    private static final long CEILING_GAME_TIME = CEILING.getTicks();
    private static final UUID TARGET = new UUID(0L, 1L);
    private static final UUID OTHER_TARGET = new UUID(0L, 2L);
    private static final CivilDateTime EARLY = new CivilDateTime(10L);
    private static final CivilDateTime LATE_CAP = new CivilDateTime(5_000L);
    private static final CivilDateTime EARLIER_CAP = new CivilDateTime(2_000L);

    private final InteractionTargetClaims claims = new InteractionTargetClaims();

    @Test
    void acquiredTarget_isHeldUntilItsRunReleases() {
        // Arrange
        InstalledForegroundRun run = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        this.claims.acquire(run, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act
        boolean heldBeforeRelease = this.claims.isHeld(TARGET, InteractionCategory.PETTING, 1L, EARLY);
        this.claims.release(run.getId());
        boolean heldAfterRelease = this.claims.isHeld(TARGET, InteractionCategory.PETTING, 1L, EARLY);

        // Assert
        assertTrue(heldBeforeRelease);
        assertFalse(heldAfterRelease);
    }

    @Test
    void release_byAnotherRunId_leavesTheClaimHeld() {
        // Arrange
        InstalledForegroundRun owner = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        this.claims.acquire(owner, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act
        this.claims.release(new ForegroundRunId(2L));

        // Assert
        assertTrue(this.claims.isHeld(TARGET, InteractionCategory.PETTING, 1L, EARLY));
    }

    @Test
    void categories_areHeldIndependently() {
        // Arrange
        InstalledForegroundRun petting = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        InstalledForegroundRun donation = InstalledRunFixtures.newRun(2L, 0L, CEILING, null);
        this.claims.acquire(petting, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act
        boolean donationHeldBeforeItsClaim = this.claims.isHeld(TARGET, InteractionCategory.DONATION, 1L, EARLY);
        this.claims.acquire(donation, TARGET, InteractionCategory.DONATION, 0L, EARLY);
        this.claims.release(petting.getId());

        // Assert
        assertFalse(donationHeldBeforeItsClaim);
        assertFalse(this.claims.isHeld(TARGET, InteractionCategory.PETTING, 1L, EARLY));
        assertTrue(this.claims.isHeld(TARGET, InteractionCategory.DONATION, 1L, EARLY));
    }

    @Test
    void claim_expiresWhenItsOwnersCeilingIsReached() {
        // Arrange
        InstalledForegroundRun run = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        this.claims.acquire(run, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act and Assert
        assertTrue(this.claims.isHeld(TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME - 1, EARLY));
        assertFalse(this.claims.isHeld(TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME, EARLY));
    }

    @Test
    void claim_expiresWhenItsOwnersCivilCapIsReached() {
        // Arrange
        InstalledForegroundRun run = InstalledRunFixtures.newRun(1L, 0L, CEILING, EARLIER_CAP);
        this.claims.acquire(run, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act and Assert
        assertTrue(this.claims.isHeld(TARGET, InteractionCategory.PETTING, 1L, new CivilDateTime(EARLIER_CAP.dayTime() - 1)));
        assertFalse(this.claims.isHeld(TARGET, InteractionCategory.PETTING, 1L, EARLIER_CAP));
    }

    @Test
    void claim_underFrozenCivilTime_stillExpiresAtTheCeiling() {
        // Arrange
        InstalledForegroundRun run = InstalledRunFixtures.newRun(1L, 0L, CEILING, LATE_CAP);
        this.claims.acquire(run, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act and Assert
        assertTrue(this.claims.isHeld(TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME - 1, EARLY));
        assertFalse(this.claims.isHeld(TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME, EARLY));
    }

    @Test
    void acquire_sweepsExpiredClaimsSoTheirTargetsCanBeTakenAgain() {
        // Arrange
        InstalledForegroundRun stale = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        InstalledForegroundRun next = InstalledRunFixtures.newRun(2L, CEILING_GAME_TIME, CEILING, null);
        this.claims.acquire(stale, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act
        this.claims.acquire(next, TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME, EARLY);

        // Assert
        assertTrue(this.claims.isHeld(TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME, EARLY));
    }

    @Test
    void release_byAnExpiredOwner_doesNotFreeTheTargetsNewHolder() {
        // Arrange
        InstalledForegroundRun stale = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        InstalledForegroundRun next = InstalledRunFixtures.newRun(2L, CEILING_GAME_TIME, CEILING, null);
        this.claims.acquire(stale, TARGET, InteractionCategory.PETTING, 0L, EARLY);
        this.claims.acquire(next, TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME, EARLY);

        // Act
        this.claims.release(stale.getId());

        // Assert
        assertTrue(this.claims.isHeld(TARGET, InteractionCategory.PETTING, CEILING_GAME_TIME, EARLY));
    }

    @Test
    void acquire_ofATargetAnotherLiveRunHolds_failsFast() {
        // Arrange
        InstalledForegroundRun holder = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        InstalledForegroundRun intruder = InstalledRunFixtures.newRun(2L, 0L, CEILING, null);
        this.claims.acquire(holder, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act and Assert
        assertThrows(IllegalStateException.class,
                () -> this.claims.acquire(intruder, TARGET, InteractionCategory.PETTING, 1L, EARLY));
    }

    @Test
    void acquire_byARunThatAlreadyHoldsAClaim_failsFast() {
        // Arrange
        InstalledForegroundRun run = InstalledRunFixtures.newRun(1L, 0L, CEILING, null);
        this.claims.acquire(run, TARGET, InteractionCategory.PETTING, 0L, EARLY);

        // Act and Assert
        assertThrows(IllegalStateException.class,
                () -> this.claims.acquire(run, OTHER_TARGET, InteractionCategory.PETTING, 1L, EARLY));
    }

}
