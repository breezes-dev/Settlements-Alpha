package dev.breezes.settlements.application.ai.situational;

import dev.breezes.settlements.domain.ai.planning.invocation.BehaviorInvocation;
import dev.breezes.settlements.domain.ai.situational.SituationalTier;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Arrays;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SituationalIntentionStateTestSupport {

    public static List<BehaviorInvocation> adoptedInvocations(SituationalIntentionState state) {
        return Arrays.stream(SituationalTier.values())
                .flatMap(tier -> state.intentionsInTier(tier).stream())
                .map(SituationalIntentionState.CompiledIntention::invocation)
                .toList();
    }

}
