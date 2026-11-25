package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import dev.breezes.settlements.domain.ai.execution.CadenceMark;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class BehaviorCadenceFactsTest {

    private static final BehaviorKey KEY = BehaviorKey.of("test_behavior");
    private static final BehaviorKey OTHER_KEY = BehaviorKey.of("other_behavior");
    private static final long SEED = 11L;

    private final BehaviorCadenceFacts facts = new BehaviorCadenceFacts(new Random(SEED));

    @Test
    void latest_whenNothingWasRecorded_returnsNull() {
        // Act
        CadenceMark mark = this.facts.latest(KEY, CadenceFactKind.RUN_ENDED);

        // Assert
        assertNull(mark);
    }

    @Test
    void record_marksTheTimeItWasRecordedAt() {
        // Act
        this.facts.record(KEY, CadenceFactKind.EFFECT_COMMITTED, 1_234L);

        // Assert
        assertEquals(1_234L, this.facts.latest(KEY, CadenceFactKind.EFFECT_COMMITTED).gameTime());
    }

    @Test
    void record_whenTheSameKindIsRecordedAgain_keepsOnlyTheLatestMark() {
        // Arrange
        this.facts.record(KEY, CadenceFactKind.RUN_ENDED, 100L);

        // Act
        this.facts.record(KEY, CadenceFactKind.RUN_ENDED, 300L);

        // Assert
        assertEquals(300L, this.facts.latest(KEY, CadenceFactKind.RUN_ENDED).gameTime());
    }

    @Test
    void record_whenAnotherKindIsRecordedLater_leavesTheEarlierKindsMarkUnchanged() {
        // Arrange
        this.facts.record(KEY, CadenceFactKind.EFFECT_COMMITTED, 100L);
        CadenceMark effectMark = this.facts.latest(KEY, CadenceFactKind.EFFECT_COMMITTED);

        // Act
        this.facts.record(KEY, CadenceFactKind.RUN_ENDED, 200L);
        this.facts.record(KEY, CadenceFactKind.ATTEMPT_FAILED, 300L);

        // Assert
        assertSame(effectMark, this.facts.latest(KEY, CadenceFactKind.EFFECT_COMMITTED));
    }

    @Test
    void record_keepsEachBehaviorsMarksSeparate() {
        // Act
        this.facts.record(KEY, CadenceFactKind.RUN_ENDED, 100L);

        // Assert
        assertNull(this.facts.latest(OTHER_KEY, CadenceFactKind.RUN_ENDED));
    }

    @Test
    void latest_returnsTheSameMarkOnEveryRead() {
        // Arrange
        this.facts.record(KEY, CadenceFactKind.RUN_ENDED, 100L);

        // Act
        CadenceMark first = this.facts.latest(KEY, CadenceFactKind.RUN_ENDED);
        CadenceMark second = this.facts.latest(KEY, CadenceFactKind.RUN_ENDED);

        // Assert
        assertSame(first, second);
    }

    @Test
    void record_drawsAFreshVariationForEachMark() {
        // Act
        this.facts.record(KEY, CadenceFactKind.RUN_ENDED, 100L);
        this.facts.record(OTHER_KEY, CadenceFactKind.RUN_ENDED, 100L);

        // Assert
        assertNotEquals(this.facts.latest(KEY, CadenceFactKind.RUN_ENDED).variation(),
                this.facts.latest(OTHER_KEY, CadenceFactKind.RUN_ENDED).variation());
    }

}
