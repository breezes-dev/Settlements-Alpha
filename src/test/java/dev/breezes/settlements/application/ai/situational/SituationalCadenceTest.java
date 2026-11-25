package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFacts;
import dev.breezes.settlements.application.ai.execution.BehaviorCadenceFactsTestSupport;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.execution.CadenceMark;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.domain.time.ClockTicksRange;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SituationalCadenceTest {

    private static final BehaviorKey KEY = BehaviorKey.of("test_behavior");
    private static final BehaviorKey OTHER_KEY = BehaviorKey.of("other_behavior");
    private static final long SEED = 3L;
    private static final long MARK_TIME = 10_000L;
    private static final ClockTicks SPACING = ClockTicks.of(400);
    private static final ClockTicks THROTTLE = ClockTicks.of(100);
    private static final ClockTicksRange SPACING_RANGE = ClockTicksRange.between(ClockTicks.of(100), ClockTicks.of(300));

    private final BehaviorCadenceFacts facts = new BehaviorCadenceFacts(new Random(SEED));

    @Test
    void isWaiting_forNone_isNeverWaitingWhateverWasRecorded() {
        // Arrange
        this.record(KEY, CadenceFactKind.EFFECT_COMMITTED);
        this.record(KEY, CadenceFactKind.RUN_ENDED);
        this.record(KEY, CadenceFactKind.ATTEMPT_FAILED);

        // Act
        boolean waiting = SituationalCadence.NONE.isWaiting(this.facts, MARK_TIME);

        // Assert
        assertFalse(waiting);
    }

    @Test
    void isWaiting_whenNothingWasRecorded_isNotWaiting() {
        // Arrange
        SituationalCadence cadence = spacedFromEffectAndThrottled();

        // Act
        boolean waiting = cadence.isWaiting(this.facts, MARK_TIME);

        // Assert
        assertFalse(waiting);
    }

    @Test
    void isWaiting_forSpacingFromTheEffect_waitsFromTheEffectEvenAfterTheRunEnded() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.spacedFromEffect(KEY, ClockTicksRange.of(SPACING));
        this.record(KEY, CadenceFactKind.EFFECT_COMMITTED);
        BehaviorCadenceFactsTestSupport.record(this.facts, KEY, CadenceFactKind.RUN_ENDED, MARK_TIME + SPACING.getTicks() + 50);

        // Act
        boolean waitingLateRunEnd = cadence.isWaiting(this.facts, MARK_TIME + SPACING.getTicks() - 1);
        boolean waitingAfterEffectSpacing = cadence.isWaiting(this.facts, MARK_TIME + SPACING.getTicks());

        // Assert
        assertTrue(waitingLateRunEnd);
        assertFalse(waitingAfterEffectSpacing);
    }

    @Test
    void isWaiting_forSpacingFromTheEffect_ignoresTheRunEndingBeforeAnEffect() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.spacedFromEffect(KEY, ClockTicksRange.of(SPACING));
        this.record(KEY, CadenceFactKind.RUN_ENDED);

        // Act
        boolean waiting = cadence.isWaiting(this.facts, MARK_TIME);

        // Assert
        assertFalse(waiting);
    }

    @Test
    void isWaiting_forSpacingFromTheRunEnd_waitsFromTheEndEvenAfterAnEarlierEffect() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.spacedFromRunEnd(KEY, ClockTicksRange.of(SPACING));
        BehaviorCadenceFactsTestSupport.record(this.facts, KEY, CadenceFactKind.EFFECT_COMMITTED, MARK_TIME - 1_000);
        this.record(KEY, CadenceFactKind.RUN_ENDED);

        // Act
        boolean waitingJustBeforeEnd = cadence.isWaiting(this.facts, MARK_TIME + SPACING.getTicks() - 1);
        boolean waitingAtEnd = cadence.isWaiting(this.facts, MARK_TIME + SPACING.getTicks());

        // Assert
        assertTrue(waitingJustBeforeEnd);
        assertFalse(waitingAtEnd);
    }

    @Test
    void isWaiting_forSpacingFromTheRunEnd_ignoresAFailedAttempt() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.spacedFromRunEnd(KEY, ClockTicksRange.of(SPACING));
        this.record(KEY, CadenceFactKind.ATTEMPT_FAILED);

        // Act
        boolean waiting = cadence.isWaiting(this.facts, MARK_TIME);

        // Assert
        assertFalse(waiting);
    }

    @Test
    void isWaiting_forAFailedAttemptThrottle_waitsFromTheFailedAttempt() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.throttledAfterFailedAttempts(KEY, ClockTicksRange.of(THROTTLE));
        this.record(KEY, CadenceFactKind.ATTEMPT_FAILED);

        // Act
        boolean waitingJustBefore = cadence.isWaiting(this.facts, MARK_TIME + THROTTLE.getTicks() - 1);
        boolean waitingAtLength = cadence.isWaiting(this.facts, MARK_TIME + THROTTLE.getTicks());

        // Assert
        assertTrue(waitingJustBefore);
        assertFalse(waitingAtLength);
    }

    @Test
    void isWaiting_forAFailedAttemptThrottleOnly_ignoresAnEffectAndARunEnding() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.throttledAfterFailedAttempts(KEY, ClockTicksRange.of(THROTTLE));
        this.record(KEY, CadenceFactKind.EFFECT_COMMITTED);
        this.record(KEY, CadenceFactKind.RUN_ENDED);

        // Act
        boolean waiting = cadence.isWaiting(this.facts, MARK_TIME);

        // Assert
        assertFalse(waiting);
    }

    @Test
    void isWaiting_whenBothWaitsAreDeclared_waitsWhileEitherHasNotEnded() {
        // Arrange
        SituationalCadence cadence = spacedFromEffectAndThrottled();
        this.record(KEY, CadenceFactKind.EFFECT_COMMITTED);
        BehaviorCadenceFactsTestSupport.record(this.facts, KEY, CadenceFactKind.ATTEMPT_FAILED, MARK_TIME + 10);

        // Act
        boolean waitingAfterThrottleOnly = cadence.isWaiting(this.facts, MARK_TIME + 10 + THROTTLE.getTicks());
        boolean waitingAfterBoth = cadence.isWaiting(this.facts, MARK_TIME + SPACING.getTicks());

        // Assert
        assertTrue(waitingAfterThrottleOnly);
        assertFalse(waitingAfterBoth);
    }

    @Test
    void isWaiting_ignoresAnotherBehaviorsFacts() {
        // Arrange
        SituationalCadence cadence = spacedFromEffectAndThrottled();
        this.record(OTHER_KEY, CadenceFactKind.EFFECT_COMMITTED);
        this.record(OTHER_KEY, CadenceFactKind.ATTEMPT_FAILED);

        // Act
        boolean waiting = cadence.isWaiting(this.facts, MARK_TIME);

        // Assert
        assertFalse(waiting);
    }

    @Test
    void isWaiting_forARange_waitsTheLengthTheMarksVariationPicks() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.spacedFromRunEnd(KEY, SPACING_RANGE);
        this.record(KEY, CadenceFactKind.RUN_ENDED);
        CadenceMark mark = this.facts.latest(KEY, CadenceFactKind.RUN_ENDED);
        assertNotNull(mark);
        long pickedTicks = SPACING_RANGE.lengthAtFraction(mark.variation()).getTicks();

        // Act
        boolean waitingJustBefore = cadence.isWaiting(this.facts, MARK_TIME + pickedTicks - 1);
        boolean waitingAtPickedLength = cadence.isWaiting(this.facts, MARK_TIME + pickedTicks);

        // Assert
        assertTrue(waitingJustBefore);
        assertFalse(waitingAtPickedLength);
    }

    @Test
    void isWaiting_forARange_keepsOneLengthAcrossChecks() {
        // Arrange
        SituationalCadence cadence = SituationalCadence.spacedFromRunEnd(KEY, SPACING_RANGE);
        this.record(KEY, CadenceFactKind.RUN_ENDED);
        int endings = 0;
        boolean waitingBefore = true;

        for (long elapsed = 0; elapsed <= SPACING_RANGE.longest().getTicks() + 10; elapsed++) {
            // Act
            boolean waiting = cadence.isWaiting(this.facts, MARK_TIME + elapsed);

            // Assert
            if (waitingBefore && !waiting) {
                endings++;
            }
            assertFalse(!waitingBefore && waiting, "A wait that ended must not resume");
            waitingBefore = waiting;
        }
        assertTrue(endings == 1 && !waitingBefore);
    }

    @Test
    void withFailedAttemptThrottle_onNone_isRejected() {
        // Act and Assert
        assertThrows(IllegalStateException.class,
                () -> SituationalCadence.NONE.withFailedAttemptThrottle(ClockTicksRange.of(THROTTLE)));
    }

    @Test
    void withFailedAttemptThrottle_whenAThrottleIsAlreadyDeclared_isRejected() {
        // Arrange
        SituationalCadence throttled = SituationalCadence.throttledAfterFailedAttempts(KEY, ClockTicksRange.of(THROTTLE));

        // Act and Assert
        assertThrows(IllegalStateException.class, () -> throttled.withFailedAttemptThrottle(ClockTicksRange.of(THROTTLE)));
    }

    private static SituationalCadence spacedFromEffectAndThrottled() {
        return SituationalCadence.spacedFromEffect(KEY, ClockTicksRange.of(SPACING))
                .withFailedAttemptThrottle(ClockTicksRange.of(THROTTLE));
    }

    private void record(BehaviorKey key, CadenceFactKind kind) {
        BehaviorCadenceFactsTestSupport.record(this.facts, key, kind, MARK_TIME);
    }

}
