package dev.breezes.settlements.domain.animal.golem;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TuffieBodyStateTest {

    // Far longer than any timed state lasts, so a state that never moves on fails rather than hangs
    private static final int TICK_LIMIT = 100_000;

    // Rolls well clear of any chance a hit between the thresholds could reasonably carry
    private static final float FAVORABLE_ROLL = 0.1F;
    private static final float UNFAVORABLE_ROLL = 0.9F;

    @Test
    void burrowing_movesOnThroughUndergroundAndEmerging_toActive() {
        // Act
        List<TuffieBodyState> statesEntered = statesEnteredFrom(TuffieBodyState.BURROWING,
                TuffieBodyState.ACTIVE);

        // Assert
        assertEquals(List.of(TuffieBodyState.BURROWING, TuffieBodyState.UNDERGROUND,
                TuffieBodyState.EMERGING, TuffieBodyState.ACTIVE), statesEntered);
    }

    @Test
    void burrow_holdsTheTuffieInvulnerableThroughout_andHidesItExactlyWhileUnderground() {
        // Arrange
        List<String> violations = new ArrayList<>();

        // Act
        runUntil(TuffieBodyState.BURROWING, TuffieBodyState.ACTIVE, (state, ticksInState) -> {
            if (state == TuffieBodyState.ACTIVE) {
                return;
            }
            if (state.allowsMovement() || !state.isInvulnerable()) {
                violations.add(state + " frees or exposes the tuffie at tick " + ticksInState);
            }
            if (state.isVisible() == (state == TuffieBodyState.UNDERGROUND)) {
                violations.add(state + " has the wrong visibility at tick " + ticksInState);
            }
        });

        // Assert
        assertEquals(List.of(), violations);
    }

    @Test
    void folding_comesToRestFolded() {
        // Act
        List<TuffieBodyState> statesEntered = statesEnteredFrom(TuffieBodyState.FOLDING,
                TuffieBodyState.FOLDED);

        // Assert
        assertEquals(List.of(TuffieBodyState.FOLDING, TuffieBodyState.FOLDED), statesEntered);
    }

    @Test
    void unfolding_movesOnToActive() {
        // Act
        List<TuffieBodyState> statesEntered = statesEnteredFrom(TuffieBodyState.UNFOLDING,
                TuffieBodyState.ACTIVE);

        // Assert
        assertEquals(List.of(TuffieBodyState.UNFOLDING, TuffieBodyState.ACTIVE), statesEntered);
    }

    @Test
    void fold_holdsTheTuffieStillAndSquare_whileLeavingItVisibleAndHurtable() {
        // Arrange
        List<String> violations = new ArrayList<>();

        // Act
        runUntil(TuffieBodyState.FOLDING, TuffieBodyState.FOLDED, (state, ticksInState) -> {
            if (state.allowsMovement() || !state.holdsFacing()) {
                violations.add(state + " lets the tuffie move or turn at tick " + ticksInState);
            }
            if (!state.isVisible() || state.isInvulnerable()) {
                violations.add(state + " hides or shields the tuffie at tick " + ticksInState);
            }
        });

        // Assert
        assertEquals(List.of(), violations);
    }

    @Test
    void unfold_holdsTheTuffieStillUntilActive_whileLeavingItVisibleAndHurtable() {
        // Arrange
        List<String> violations = new ArrayList<>();

        // Act
        runUntil(TuffieBodyState.UNFOLDING, TuffieBodyState.ACTIVE, (state, ticksInState) -> {
            if (state != TuffieBodyState.ACTIVE && state.allowsMovement()) {
                violations.add(state + " lets the tuffie move at tick " + ticksInState);
            }
            if (!state.isVisible() || state.isInvulnerable()) {
                violations.add(state + " hides or shields the tuffie at tick " + ticksInState);
            }
        });

        // Assert
        assertEquals(List.of(), violations);
    }

    @Test
    void toppling_fallsStrugglesAndGetsUp_toActive() {
        // Act
        List<TuffieBodyState> statesEntered = statesEnteredFrom(TuffieBodyState.TOPPLING,
                TuffieBodyState.ACTIVE);

        // Assert
        assertEquals(List.of(TuffieBodyState.TOPPLING, TuffieBodyState.TOPPLED, TuffieBodyState.GETTING_UP,
                TuffieBodyState.ACTIVE), statesEntered);
    }

    @Test
    void helpedUp_movesOnToActive() {
        // Act
        List<TuffieBodyState> statesEntered = statesEnteredFrom(TuffieBodyState.HELPED_UP,
                TuffieBodyState.ACTIVE);

        // Assert
        assertEquals(List.of(TuffieBodyState.HELPED_UP, TuffieBodyState.ACTIVE), statesEntered);
    }

    @Test
    void awakening_movesOnToActive() {
        // Act
        List<TuffieBodyState> statesEntered = statesEnteredFrom(TuffieBodyState.AWAKENING,
                TuffieBodyState.ACTIVE);

        // Assert
        assertEquals(List.of(TuffieBodyState.AWAKENING, TuffieBodyState.ACTIVE), statesEntered);
    }

    @Test
    void awakening_lastsExactlyTheAwakeningDuration() {
        // Arrange
        int durationTicks = TuffieBodyState.AWAKENING_DURATION.getTicksAsInt();

        // Act
        TuffieBodyState justBeforeTheEnd = TuffieBodyState.AWAKENING.afterTicksInState(durationTicks - 1);
        TuffieBodyState atTheEnd = TuffieBodyState.AWAKENING.afterTicksInState(durationTicks);

        // Assert
        assertEquals(TuffieBodyState.AWAKENING, justBeforeTheEnd);
        assertEquals(TuffieBodyState.ACTIVE, atTheEnd);
    }

    @Test
    void awakening_holdsTheTuffieStillVisibleAndInvulnerableUntilActive_withoutHoldingItsFacing() {
        // Arrange
        List<String> violations = new ArrayList<>();

        // Act
        runUntil(TuffieBodyState.AWAKENING, TuffieBodyState.ACTIVE, (state, ticksInState) -> {
            if (state == TuffieBodyState.ACTIVE) {
                return;
            }
            if (state.allowsMovement() || state.holdsFacing()) {
                violations.add(state + " frees or squares the tuffie at tick " + ticksInState);
            }
            if (!state.isVisible() || !state.isInvulnerable()) {
                violations.add(state + " hides or exposes the tuffie at tick " + ticksInState);
            }
        });

        // Assert
        assertEquals(List.of(), violations);
    }

    @ParameterizedTest
    @EnumSource(value = TuffieBodyState.class, names = {"TOPPLING", "TOPPLED", "GETTING_UP", "HELPED_UP"})
    void downState_holdsTheTuffieStill_whileLeavingItVisibleAndHurtable(TuffieBodyState downState) {
        // Act, Assert
        assertTrue(downState.isDown());
        assertFalse(downState.allowsMovement());
        assertTrue(downState.holdsFacing());
        assertTrue(downState.isVisible());
        assertFalse(downState.isInvulnerable());
        assertFalse(downState.hasCubeHitbox());
    }

    @ParameterizedTest
    @EnumSource(value = TuffieBodyState.class, names = {"TOPPLING", "TOPPLED", "GETTING_UP", "HELPED_UP"},
            mode = EnumSource.Mode.EXCLUDE)
    void upOrHeldInAnotherWay_isNotDown(TuffieBodyState state) {
        // Act
        boolean down = state.isDown();

        // Assert
        assertFalse(down);
    }

    @ParameterizedTest
    @EnumSource(value = TuffieBodyState.class, names = {"TOPPLING", "TOPPLED", "GETTING_UP", "HELPED_UP"})
    void downState_neverUnfoldsOnFoldRelease(TuffieBodyState downState) {
        // Act
        TuffieBodyState afterRelease = downState.afterFoldReleased();

        // Assert
        assertEquals(downState, afterRelease);
    }

    @ParameterizedTest
    @EnumSource(TuffieBodyState.class)
    void hitBetweenTheThresholds_toppleOnlyOnAFavorableRoll_andOnlyFromActive(TuffieBodyState state) {
        // Arrange
        float healthLost = (TuffieBodyState.TOPPLE_CHANCE_HEALTH_LOST
                + TuffieBodyState.TOPPLE_GUARANTEED_HEALTH_LOST) / 2.0F;

        // Act
        TuffieBodyState afterFavorableRoll = state.afterDamageTaken(healthLost, FAVORABLE_ROLL);
        TuffieBodyState afterUnfavorableRoll = state.afterDamageTaken(healthLost, UNFAVORABLE_ROLL);

        // Assert
        assertEquals(state == TuffieBodyState.ACTIVE ? TuffieBodyState.TOPPLING : state, afterFavorableRoll);
        assertEquals(state, afterUnfavorableRoll);
    }

    @ParameterizedTest
    @ValueSource(floats = {FAVORABLE_ROLL, UNFAVORABLE_ROLL, 0.0F, 0.999F})
    void hitAtOrAboveTheGuaranteedThreshold_alwaysTopplesAnActiveTuffie(float roll) {
        // Act
        TuffieBodyState atThreshold = TuffieBodyState.ACTIVE.afterDamageTaken(
                TuffieBodyState.TOPPLE_GUARANTEED_HEALTH_LOST, roll);
        TuffieBodyState wellAbove = TuffieBodyState.ACTIVE.afterDamageTaken(
                TuffieBodyState.TOPPLE_GUARANTEED_HEALTH_LOST + 10.0F, roll);

        // Assert
        assertEquals(TuffieBodyState.TOPPLING, atThreshold);
        assertEquals(TuffieBodyState.TOPPLING, wellAbove);
    }

    @ParameterizedTest
    @ValueSource(floats = {FAVORABLE_ROLL, UNFAVORABLE_ROLL, 0.0F, 0.999F})
    void hitAtOrBelowTheChanceThreshold_neverTopplesAnActiveTuffie(float roll) {
        // Act
        TuffieBodyState atThreshold = TuffieBodyState.ACTIVE.afterDamageTaken(
                TuffieBodyState.TOPPLE_CHANCE_HEALTH_LOST, roll);
        TuffieBodyState wellBelow = TuffieBodyState.ACTIVE.afterDamageTaken(
                TuffieBodyState.TOPPLE_CHANCE_HEALTH_LOST / 2.0F, roll);

        // Assert
        assertEquals(TuffieBodyState.ACTIVE, atThreshold);
        assertEquals(TuffieBodyState.ACTIVE, wellBelow);
    }

    @ParameterizedTest
    @EnumSource(TuffieBodyState.class)
    void help_movesOnlyAStrugglingTuffie_toHelpedUp(TuffieBodyState state) {
        // Act
        TuffieBodyState afterHelp = state.afterHelped();

        // Assert
        assertEquals(state == TuffieBodyState.TOPPLED ? TuffieBodyState.HELPED_UP : state, afterHelp);
    }

    @ParameterizedTest
    @EnumSource(value = TuffieBodyState.class, names = {"ACTIVE", "FOLDED"})
    void settledState_neverMovesOnByItself(TuffieBodyState settledState) {
        // Act
        TuffieBodyState afterLongestStay = settledState.afterTicksInState(Integer.MAX_VALUE);

        // Assert
        assertEquals(settledState, afterLongestStay);
    }

    @ParameterizedTest
    @EnumSource(value = TuffieBodyState.class, names = {"FOLDING", "FOLDED"})
    void releasedFold_unfolds(TuffieBodyState foldState) {
        // Act
        TuffieBodyState afterRelease = foldState.afterFoldReleased();

        // Assert
        assertEquals(TuffieBodyState.UNFOLDING, afterRelease);
    }

    @ParameterizedTest
    @EnumSource(value = TuffieBodyState.class, names = {"FOLDING", "FOLDED"}, mode = EnumSource.Mode.EXCLUDE)
    void releasingAFold_leavesAStateWithoutOneAsItIs(TuffieBodyState state) {
        // Act
        TuffieBodyState afterRelease = state.afterFoldReleased();

        // Assert
        assertEquals(state, afterRelease);
    }

    @ParameterizedTest
    @EnumSource(TuffieBodyState.class)
    void onlyTheFoldedBody_usesTheCubeHitbox(TuffieBodyState state) {
        // Act
        boolean cubeHitbox = state.hasCubeHitbox();

        // Assert
        assertEquals(state == TuffieBodyState.FOLDED, cubeHitbox);
    }

    @Test
    void active_isFreeVulnerableAndVisible_andTurns() {
        // Act, Assert
        assertTrue(TuffieBodyState.ACTIVE.allowsMovement());
        assertFalse(TuffieBodyState.ACTIVE.isInvulnerable());
        assertTrue(TuffieBodyState.ACTIVE.isVisible());
        assertFalse(TuffieBodyState.ACTIVE.holdsFacing());
    }

    @ParameterizedTest
    @EnumSource(value = TuffieBodyState.class, names = {"BURROWING", "UNDERGROUND", "EMERGING", "FOLDING",
            "UNFOLDING", "TOPPLING", "TOPPLED", "GETTING_UP", "HELPED_UP", "AWAKENING"})
    void timedState_holdsThroughItsFirstTick(TuffieBodyState timedState) {
        // Act
        TuffieBodyState afterFirstTick = timedState.afterTicksInState(1);

        // Assert
        assertEquals(timedState, afterFirstTick);
    }

    @ParameterizedTest
    @EnumSource(TuffieBodyState.class)
    void onlyTheFoldedState_savesUnderItsOwnName(TuffieBodyState state) {
        // Act
        String saveName = state.toSaveName();

        // Assert
        assertEquals(state == TuffieBodyState.FOLDED ? "folded" : "active", saveName);
    }

    @Test
    void saveNames_loadTheStatesSavedWorldsHold() {
        // Act, Assert
        assertEquals(TuffieBodyState.ACTIVE, TuffieBodyState.fromSaveName("active"));
        assertEquals(TuffieBodyState.FOLDED, TuffieBodyState.fromSaveName("folded"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "burrowing", "FOLDED"})
    void unknownSaveName_loadsActive(String unknownSaveName) {
        // Act
        TuffieBodyState loaded = TuffieBodyState.fromSaveName(unknownSaveName);

        // Assert
        assertEquals(TuffieBodyState.ACTIVE, loaded);
    }

    @ParameterizedTest
    @EnumSource(TuffieBodyState.class)
    void networkByte_decodesToTheSameState(TuffieBodyState state) {
        // Act
        TuffieBodyState decoded = TuffieBodyState.fromNetworkByte(state.toNetworkByte());

        // Assert
        assertEquals(state, decoded);
    }

    @ParameterizedTest
    @MethodSource("unknownNetworkBytes")
    void unknownNetworkByte_decodesToActive(byte unknownState) {
        // Act
        TuffieBodyState decoded = TuffieBodyState.fromNetworkByte(unknownState);

        // Assert
        assertEquals(TuffieBodyState.ACTIVE, decoded);
    }

    private static Stream<Byte> unknownNetworkBytes() {
        // Check the first invalid index for an off-by-one error and the high bytes for signed indexing
        return Stream.of((byte) TuffieBodyState.values().length, Byte.MAX_VALUE, Byte.MIN_VALUE, (byte) -1);
    }

    /**
     * The sequence of states visited, including the starting state and the first visit to the destination.
     */
    private static List<TuffieBodyState> statesEnteredFrom(TuffieBodyState startingState,
                                                           TuffieBodyState destination) {
        List<TuffieBodyState> statesEntered = new ArrayList<>();
        runUntil(startingState, destination, (state, ticksInState) -> {
            if (ticksInState == 0) {
                statesEntered.add(state);
            }
        });
        return statesEntered;
    }

    /**
     * Advances timed transitions without releasing a fold. Reports each tick from entry into the starting state
     * through entry into the destination, counting from zero in each state.
     *
     * @throws AssertionError if the destination is absent from the first TICK_LIMIT observations
     */
    private static void runUntil(TuffieBodyState startingState,
                                 TuffieBodyState destination,
                                 TickObserver observer) {
        TuffieBodyState state = startingState;
        int ticksInState = 0;
        for (int tick = 0; tick < TICK_LIMIT; tick++) {
            observer.observe(state, ticksInState);
            if (state == destination) {
                return;
            }

            ticksInState++;
            TuffieBodyState nextState = state.afterTicksInState(ticksInState);
            if (nextState != state) {
                state = nextState;
                ticksInState = 0;
            }
        }
        throw new AssertionError("The tuffie was still " + state + " after " + TICK_LIMIT + " ticks");
    }

    @FunctionalInterface
    private interface TickObserver {

        void observe(TuffieBodyState state, int ticksInState);

    }

}
