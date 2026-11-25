package dev.breezes.settlements.application.ai.execution;

import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.execution.CadenceFactKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Lets tests outside the execution package seed cadence facts, which production writes only through the execution
 * state.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BehaviorCadenceFactsTestSupport {

    public static void record(BehaviorCadenceFacts facts, BehaviorKey behaviorKey, CadenceFactKind kind, long gameTime) {
        facts.record(behaviorKey, kind, gameTime);
    }

}
