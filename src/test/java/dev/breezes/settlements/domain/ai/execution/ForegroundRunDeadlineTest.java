package dev.breezes.settlements.domain.ai.execution;

import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.world.CivilDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ForegroundRunDeadlineTest {

    private static final ClockTicks RUN_CEILING = ClockTicks.seconds(30);
    private static final long START_GAME_TIME = 5_000L;
    private static final long EARLIER_CEILING_GAME_TIME = 6_000L;
    private static final long LATER_CEILING_GAME_TIME = 7_000L;

    private static final CivilDateTime EARLIER_CIVIL_CAP = new CivilDateTime(30_000L);
    private static final CivilDateTime LATER_CIVIL_CAP = new CivilDateTime(31_000L);

    @Test
    void startingAt_reachesTheCeilingAtItsGameTime_andNotOneTickBefore() {
        // Arrange
        ForegroundRunDeadline deadline = ForegroundRunDeadline.startingAt(START_GAME_TIME, RUN_CEILING);
        long ceilingGameTime = START_GAME_TIME + RUN_CEILING.getTicks();

        // Act
        ExecutionEndingReason reachedOneTickBefore = deadline.reachedLimitAt(ceilingGameTime - 1, EARLIER_CIVIL_CAP);
        ExecutionEndingReason reachedAtCeiling = deadline.reachedLimitAt(ceilingGameTime, EARLIER_CIVIL_CAP);

        // Assert
        assertNull(reachedOneTickBefore);
        assertEquals(ExecutionEndingReason.RUN_CEILING_REACHED, reachedAtCeiling);
    }

    @Test
    void startingAt_reachesNoLimitByCivilTime() {
        // Arrange
        ForegroundRunDeadline deadline = ForegroundRunDeadline.startingAt(START_GAME_TIME, RUN_CEILING);
        CivilDateTime farFutureCivilDateTime = new CivilDateTime(Long.MAX_VALUE);

        // Act
        ExecutionEndingReason reached = deadline.reachedLimitAt(START_GAME_TIME, farFutureCivilDateTime);

        // Assert
        assertNull(reached);
    }

    @Test
    void startingAt_reachesNoLimitEarly_whenTheCeilingWouldOverflow() {
        // Arrange
        long startGameTime = Long.MAX_VALUE - RUN_CEILING.getTicks() + 1;
        ForegroundRunDeadline deadline = ForegroundRunDeadline.startingAt(startGameTime, RUN_CEILING);

        // Act
        ExecutionEndingReason reachedAtStart = deadline.reachedLimitAt(startGameTime, EARLIER_CIVIL_CAP);
        ExecutionEndingReason reachedBeforeTheLargestGameTime =
                deadline.reachedLimitAt(Long.MAX_VALUE - 1, EARLIER_CIVIL_CAP);

        // Assert
        assertNull(reachedAtStart);
        assertNull(reachedBeforeTheLargestGameTime);
    }

    @Test
    void startingAt_rejectsAZeroCeiling() {
        // Act, Assert
        assertThrows(IllegalArgumentException.class,
                () -> ForegroundRunDeadline.startingAt(START_GAME_TIME, ClockTicks.ZERO));
    }

    @Test
    void reachedLimitAt_reportsTheCapAtTheCivilCap_andNothingOneTickBefore() {
        // Arrange
        ForegroundRunDeadline deadline = new ForegroundRunDeadline(LATER_CEILING_GAME_TIME, EARLIER_CIVIL_CAP);
        CivilDateTime oneTickBeforeCap = new CivilDateTime(EARLIER_CIVIL_CAP.dayTime() - 1);

        // Act
        ExecutionEndingReason reachedOneTickBefore = deadline.reachedLimitAt(START_GAME_TIME, oneTickBeforeCap);
        ExecutionEndingReason reachedAtCap = deadline.reachedLimitAt(START_GAME_TIME, EARLIER_CIVIL_CAP);

        // Assert
        assertNull(reachedOneTickBefore);
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, reachedAtCap);
    }

    @Test
    void reachedLimitAt_reportsTheCeiling_whileDaylightStaysFrozenBeforeTheCivilCap() {
        // Arrange
        ForegroundRunDeadline deadline = new ForegroundRunDeadline(EARLIER_CEILING_GAME_TIME, LATER_CIVIL_CAP);
        CivilDateTime frozenCivilDateTime = EARLIER_CIVIL_CAP;

        // Act
        ExecutionEndingReason reached = deadline.reachedLimitAt(EARLIER_CEILING_GAME_TIME, frozenCivilDateTime);

        // Assert
        assertEquals(ExecutionEndingReason.RUN_CEILING_REACHED, reached);
    }

    @Test
    void reachedLimitAt_reportsTheCap_whenTheCeilingIsReachedAtTheSameTime() {
        // Arrange
        ForegroundRunDeadline deadline = new ForegroundRunDeadline(EARLIER_CEILING_GAME_TIME, EARLIER_CIVIL_CAP);

        // Act
        ExecutionEndingReason reached = deadline.reachedLimitAt(EARLIER_CEILING_GAME_TIME, EARLIER_CIVIL_CAP);

        // Assert
        assertEquals(ExecutionEndingReason.BLOCK_BOUNDARY_CAP_REACHED, reached);
    }

    @Test
    void withCivilCapNoLaterThan_keepsTheEarlierCap_inEitherOrder() {
        // Arrange
        ForegroundRunDeadline earlierCapped = new ForegroundRunDeadline(LATER_CEILING_GAME_TIME, EARLIER_CIVIL_CAP);
        ForegroundRunDeadline laterCapped = new ForegroundRunDeadline(LATER_CEILING_GAME_TIME, LATER_CIVIL_CAP);

        // Act
        ForegroundRunDeadline offeredLaterCap = earlierCapped.withCivilCapNoLaterThan(LATER_CIVIL_CAP);
        ForegroundRunDeadline offeredEarlierCap = laterCapped.withCivilCapNoLaterThan(EARLIER_CIVIL_CAP);

        // Assert
        assertEquals(earlierCapped, offeredLaterCap);
        assertEquals(earlierCapped, offeredEarlierCap);
    }

    @Test
    void withCivilCapNoLaterThan_addsTheCapAndKeepsTheCeiling_whenThereIsNoCap() {
        // Arrange
        ForegroundRunDeadline uncapped = ForegroundRunDeadline.startingAt(START_GAME_TIME, RUN_CEILING);

        // Act
        ForegroundRunDeadline capped = uncapped.withCivilCapNoLaterThan(LATER_CIVIL_CAP);

        // Assert
        assertEquals(START_GAME_TIME + RUN_CEILING.getTicks(), capped.ceilingGameTime());
        assertEquals(LATER_CIVIL_CAP, capped.civilCap());
    }

}
