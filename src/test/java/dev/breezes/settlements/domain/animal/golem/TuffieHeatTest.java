package dev.breezes.settlements.domain.animal.golem;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TuffieHeatTest {

    private static final long NOW = 100_000L;
    private static final long NEVER_HEATED = 0L;
    private static final int TICK_LIMIT = 1_000_000;

    @Test
    void oneTickInSource_fromCold_makesTheTuffieHot_butFarFromFull() {
        // Act
        long hotUntil = TuffieHeat.hotUntilAfterTickInSource(NEVER_HEATED, NOW);

        // Assert
        assertTrue(TuffieHeat.isHot(hotUntil, NOW));
        assertTrue(TuffieHeat.heatLeft(hotUntil, NOW) < 0.5F);
    }

    @Test
    void ticksInSource_raiseTheHeatEachTick_untilFull_thenHoldIt() {
        // Arrange
        long hotUntil = NEVER_HEATED;
        long gameTime = NOW;
        float previousHeat = 0.0F;
        boolean roseEveryTick = true;
        boolean reachedFull = false;

        // Act
        for (int tick = 0; tick < TICK_LIMIT && !reachedFull; tick++, gameTime++) {
            hotUntil = TuffieHeat.hotUntilAfterTickInSource(hotUntil, gameTime);
            float heat = TuffieHeat.heatLeft(hotUntil, gameTime);
            roseEveryTick &= heat > previousHeat;
            previousHeat = heat;
            reachedFull = heat == 1.0F;
        }
        long heldHotUntil = TuffieHeat.hotUntilAfterTickInSource(hotUntil, gameTime);

        // Assert
        assertTrue(roseEveryTick);
        assertTrue(reachedFull);
        assertEquals(1.0F, TuffieHeat.heatLeft(heldHotUntil, gameTime), 1.0E-6F);
    }

    @Test
    void tuffieNeverHeated_isCold() {
        // Act
        boolean hot = TuffieHeat.isHot(NEVER_HEATED, NOW);

        // Assert
        assertFalse(hot);
    }

    @Test
    void tuffieQuenchedAtNow_isColdAtOnce() {
        // Act
        boolean hot = TuffieHeat.isHot(NOW, NOW);

        // Assert
        assertFalse(hot);
    }

    @Test
    void heatLeft_fallsSteadilyFromFull_toEmptyOnceCold() {
        // Arrange
        long hotUntil = heatToFull();
        long span = hotUntil - NOW;

        // Act
        float halfwayThrough = TuffieHeat.heatLeft(hotUntil, NOW + span / 2.0D);
        float aTickLater = TuffieHeat.heatLeft(hotUntil, NOW + 1.0D);
        float halfATickLater = TuffieHeat.heatLeft(hotUntil, NOW + 0.5D);
        float atExpiry = TuffieHeat.heatLeft(hotUntil, hotUntil);
        float longAfterExpiry = TuffieHeat.heatLeft(hotUntil, hotUntil + 1_000_000L);
        float neverHeated = TuffieHeat.heatLeft(NEVER_HEATED, NOW);

        // Assert
        assertEquals(0.5F, halfwayThrough, 1.0E-6F);
        assertTrue(aTickLater < halfATickLater);
        assertTrue(halfATickLater < 1.0F);
        assertEquals(0.0F, atExpiry, 1.0E-6F);
        assertEquals(0.0F, longAfterExpiry, 1.0E-6F);
        assertEquals(0.0F, neverHeated, 1.0E-6F);
    }

    @Test
    void sync_isNeverNeeded_whenTheCopyMatches() {
        // Arrange
        long hotUntil = heatToFull();

        // Act
        boolean neededWhileHeating = TuffieHeat.needsSync(hotUntil, hotUntil, true);
        boolean neededOutOfSource = TuffieHeat.needsSync(hotUntil, hotUntil, false);

        // Assert
        assertFalse(neededWhileHeating);
        assertFalse(neededOutOfSource);
    }

    @Test
    void sync_outOfSource_isNeededForAnyDifference() {
        // Act
        boolean needed = TuffieHeat.needsSync(NOW + 1, NOW, false);

        // Assert
        assertTrue(needed);
    }

    @Test
    void sync_whileHeating_skipsATickAtFullHeat_butNotTheFirstTickFromCold() {
        // Arrange
        long fullHotUntil = heatToFull();
        long oneMoreTickAtFull = TuffieHeat.hotUntilAfterTickInSource(fullHotUntil, NOW + 1);
        long firstTickFromCold = TuffieHeat.hotUntilAfterTickInSource(NEVER_HEATED, NOW);

        // Act
        boolean neededAtFull = TuffieHeat.needsSync(fullHotUntil, oneMoreTickAtFull, true);
        boolean neededFromCold = TuffieHeat.needsSync(NEVER_HEATED, firstTickFromCold, true);

        // Assert
        assertFalse(neededAtFull);
        assertTrue(neededFromCold);
    }

    /**
     * Returns the hot-until time of a tuffie kept in a source until full, with the game time back at {@link #NOW}.
     */
    private static long heatToFull() {
        long hotUntil = NEVER_HEATED;
        for (int tick = 0; tick < TICK_LIMIT && TuffieHeat.heatLeft(hotUntil, NOW) < 1.0F; tick++) {
            hotUntil = TuffieHeat.hotUntilAfterTickInSource(hotUntil, NOW);
        }
        return hotUntil;
    }

}
